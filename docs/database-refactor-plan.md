# WordMemory 数据层重构方案（单库 + 目录项行 + 单词行）

> 目标：保留「ext2 式目录项 + 按需向下读取 + 根目录 0 号」的语义，去掉「双数据库」「父行 JSON 存目录项」「每文件一行 JSON 存单词」「SharedPreferences 手工维护主键」四层冗余。
>
> 本文只描述改造方案，不包含代码提交。涉及文件路径均相对于 `app/src/main/java/com/sunnyweather/wordmemory/`。

---

## 0. 目标结构

单库两表，主键全部交给 SQLite：

```
app_database (version 3)
├─ node  一行一个目录项/文件节点
│    id        INTEGER PK AUTOINCREMENT
│    parentId  INTEGER NULL（根节点为 NULL）
│    name      TEXT
│    isFile    INTEGER (Boolean)
│    index(parentId)、(parentId, name) unique
│    FK parentId -> node.id ON DELETE CASCADE
└─ word  一行一个单词
     id        INTEGER PK AUTOINCREMENT
     ownerId   INTEGER（所属文件节点）
     word      TEXT
     translate TEXT
     like      INTEGER (Boolean)
     index(ownerId)、(ownerId, like)
     FK ownerId -> node.id ON DELETE CASCADE
```

根节点仍由 `RoomDatabase.Callback` 写入：

```sql
INSERT OR IGNORE INTO node (id, parentId, name, isFile) VALUES (0, NULL, '根目录', 0);
```

> 注意：Room 对 `autoGenerate` 的 `Long` 主键会把 0 当作"未赋值"，所以根节点必须用原始 SQL 插入，不能走 DAO。

读取仍然是按需的：打开某目录只查 `WHERE parentId = ?`；打开某文件只查 `WHERE ownerId = ?`，不会加载整棵树。

---

## 1. 变更总览

| 文件 | 变更 | 一句话说明 |
| --- | --- | --- |
| `logic/model/Node.kt` | 新增 | `Node` 实体 + `NodeSummary` 列表投影 |
| `logic/model/Word.kt` | 修改 | 删除 `Book`/`File`/`WordsList`；`Word` 加 `ownerId` |
| `logic/dao/NodeDao.kt` | 新增 | 替代 `DirectoryDao`，目录项一行一条 |
| `logic/dao/WordDao.kt` | 新增 | 替代 `WordsListDao`，单词一行一条 |
| `logic/dao/AppDatabase.kt` | 修改 | 单库两实体，去掉 `fallbackToDestructiveMigration`，根节点写 `node` |
| `logic/dao/BooksDao.kt` | 删除 | 被 `NodeDao` 取代 |
| `logic/dao/DirectoryConverters.kt` | 删除 | 不再有 JSON 目录项 |
| `logic/dao/WordsDao.kt` | 删除 | 被 `WordDao` 取代 |
| `logic/dao/WordsListConverters.kt` | 删除 | 不再有 JSON 单词列 |
| `logic/dao/WordsListDatabase.kt` | 删除 | 合并进 `AppDatabase` |
| `logic/Repository.kt` | 重写 | 去掉主键/偏好逻辑，提供节点与单词的行级 API |
| `logic/LegacyImporter.kt` | 新增（可选） | 旧双库一次性导入新库 |
| `ui/person/BookViewModel.kt` | 修改 | 列表来自查询，增删改各一条语句 |
| `ui/person/BookActivity.kt` | 修改 | 类型从 `File` 换成 `NodeSummary` |
| `ui/person/BookAdapter.kt` | 修改 | 类型改为 `List<NodeSummary>`，可展示词数 |
| `ui/person/WordViewModel.kt` | 修改 | 写穿，删除全部主键/暂存逻辑 |
| `ui/person/WordActivity.kt` | 修改 | 去掉 `onPause/onStop` 保存，批量导入单事务 |
| `ui/person/WordAdapter.kt` | 修改 | 过滤改为生成新列表，不再 `retainAll` 源数据 |
| `ui/home/MainViewModel.kt` | 修改 | 收藏过滤下推 SQL，去掉 `retainAll` |
| `ui/home/MainActivity.kt` | 修改 | 存在性检查走 `node` 查询 |
| `MyApplication.kt` | 修改 | 删除只为手工主键服务的 `sharedPreferences` |
| `app/build.gradle.kts` | 修改 | 导出 Room schema |

---

## 2. 数据模型

### 2.1 `logic/model/Node.kt`（新增）

```kotlin
@Entity(
    tableName = "node",
    indices = [
        Index("parentId"),
        Index(value = ["parentId", "name"], unique = true)
    ],
    foreignKeys = [
        ForeignKey(
            entity = Node::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Node(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentId: Long?,          // 根节点为 null，其余为父目录 id
    val name: String,
    val isFile: Boolean
)

/** 目录列表页只需要这几个字段，避免把整行实体带进 Adapter */
data class NodeSummary(
    val id: Long,
    val name: String,
    val isFile: Boolean,
    val wordCount: Int
)
```

**原因与收益**

- 目录项由"父行里的一个 JSON 数组元素"变成"数据库中的一行"，增删改只影响一行，不再重写整个父目录。
- `name` 只存一份。现在 `Book.name` 与父目录 `File.name` 各存一份，`BookViewModel.updateBookItem()` 要写两处，中途失败就会"列表是新名、打开是旧名"。
- 自引用外键 + 级联删除让"删除目录"变成一条 `DELETE`，子树和单词一起消失，不再产生孤儿行。
- `(parentId, name)` 唯一索引顺带禁止同目录重名；若不想改变现有行为，可以去掉 `unique = true`，或用 try/catch 提示。

### 2.2 `logic/model/Word.kt`（修改）

```kotlin
@Entity(
    tableName = "word",
    indices = [Index("ownerId"), Index("ownerId", "like")],
    foreignKeys = [
        ForeignKey(
            entity = Node::class,
            parentColumns = ["id"],
            childColumns = ["ownerId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Word(
    var word: String = "",
    var translate: String = "",
    var like: Boolean = false,
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var ownerId: Long = 0
)

data class Tip(var tip: String, var color: Int)
```

`Book`、`File`、`WordsList` 三个类删除。

**原因与收益**

- 单词从"整本一个 JSON 数组"变成"一行一个单词"，收藏一个词从"序列化并重写整本书"降为一行 `UPDATE`。
- 主键交给 `AUTOINCREMENT`，删除最大值后不会复用 id，适合作为 Intent/内存中的长期引用；同时删掉了全部发号逻辑。
- `id` 保留在倒数第二、`ownerId` 放在最后且都有默认值，现有 `Word(word, translate, like)` / `Word(word, translate, like, id)` 的位置参数写法不用改，仓库层统一用 `copy(id = 0, ownerId = bookId)` 归一化。
- 注意列名 `like` 是 SQL 关键字，Room 生成的 SQL 会自动加反引号；手写 `@Query` 里请写成 `` `like` = 1 ``。

---

## 3. DAO 与数据库

### 3.1 `logic/dao/NodeDao.kt`（新增，删除 `BooksDao.kt`）

```kotlin
@Dao
interface NodeDao {

    @Insert
    suspend fun insert(node: Node): Long

    @Query("UPDATE node SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM node WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM node WHERE id = :id")
    suspend fun get(id: Long): Node?

    @Query("SELECT EXISTS(SELECT 1 FROM node WHERE id = :id)")
    suspend fun exists(id: Long): Boolean

    @Query("""
        SELECT n.id AS id, n.name AS name, n.isFile AS isFile,
               (SELECT COUNT(*) FROM word w WHERE w.ownerId = n.id) AS wordCount
        FROM node n
        WHERE n.parentId = :parentId
        ORDER BY n.id
    """)
    suspend fun children(parentId: Long): List<NodeSummary>

    @Query("SELECT id FROM node WHERE parentId = :parentId AND name = :name")
    suspend fun findChild(parentId: Long, name: String): Long?
}
```

**原因与收益**

- `children(parentId)` 直接对应"打开一层目录"，带 `parentId` 索引，与书的数量无关。
- `get()` 返回可空类型，替代原来 `loadBookById` 非空返回 + `checkBookExist` 预检的组合，少一次查询，也不会抛 `EmptyResultSetException`。
- `wordCount` 子查询让单词本列表可以直接显示词数、收藏数，不必等打开后才在 `listSize` 里看到。
- `rename` 只写一行，不再需要"更新父目录 JSON + 更新子行名字"两次写。

### 3.2 `logic/dao/WordDao.kt`（新增，删除 `WordsDao.kt`）

```kotlin
@Dao
interface WordDao {

    @Insert
    suspend fun insert(word: Word): Long

    @Insert
    suspend fun insertAll(words: List<Word>): List<Long>

    @Update
    suspend fun update(word: Word)

    @Query("UPDATE word SET `like` = :like WHERE id = :id")
    suspend fun setLike(id: Long, like: Boolean)

    @Query("DELETE FROM word WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM word WHERE ownerId = :ownerId")
    suspend fun deleteByOwner(ownerId: Long)

    @Query("SELECT * FROM word WHERE ownerId = :ownerId ORDER BY id")
    suspend fun wordsOf(ownerId: Long): List<Word>

    @Query("SELECT * FROM word WHERE ownerId = :ownerId AND `like` = 1 ORDER BY id")
    suspend fun likedOf(ownerId: Long): List<Word>

    @Query("SELECT COUNT(*) FROM word WHERE ownerId = :ownerId")
    suspend fun countOf(ownerId: Long): Int
}
```

**原因与收益**

- `insert` 返回自增 id，替代原来"调用方自己 `primaryKey++`"，不可能重复也不可能为负。
- `insertAll` 一次绑定多条，批量导入从 n 次整本 JSON 写入降为一次批量插入。
- 收藏/取消收藏是单行 `UPDATE`，不再是"改内存 + 退出时重写整本书"。
- `likedOf` 把收藏过滤下推到 SQL，替代 `retainAll` 这种破坏性内存过滤。

### 3.3 `logic/dao/AppDatabase.kt`（修改）

```kotlin
@Database(version = 3, entities = [Node::class, Word::class], exportSchema = true)
abstract class AppDatabase : RoomDatabase() {

    abstract fun nodeDao(): NodeDao
    abstract fun wordDao(): WordDao

    companion object {
        private var instance: AppDatabase? = null

        @Synchronized
        fun getDatabase(context: Context): AppDatabase {
            instance?.let { return it }
            return Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "app_database")
                .addCallback(RootCallBack)
                .build()
                .apply { instance = this }
        }
    }
}

private object RootCallBack : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        db.execSQL("INSERT OR IGNORE INTO node (id, parentId, name, isFile) VALUES (0, NULL, '根目录', 0)")
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("INSERT OR IGNORE INTO node (id, parentId, name, isFile) VALUES (0, NULL, '根目录', 0)")
    }
}
```

**原因与收益**

- 两个库合并成一个，`insertBookItem` 不再需要"先插书库、再插词库"的跨库两步；批量替换、删除子树等都能用 `withTransaction` 保证原子性。
- 删除 `fallbackToDestructiveMigration()`：现在有真实 schema，升级不应再清库。
- `exportSchema = true` 后可以提交 `schemas/`，后续迁移有据可查。
- 根节点仍是 0 号，`MainActivity` 抽屉里 `putExtra("book_id", 0)` 不需要改。

### 3.4 需要删除的类

| 类 | 原因 |
| --- | --- |
| `logic/dao/BooksDao.kt` | 由 `NodeDao` 取代 |
| `logic/dao/DirectoryConverters.kt` | 目录项不再是 JSON 列 |
| `logic/dao/WordsDao.kt` | 由 `WordDao` 取代 |
| `logic/dao/WordsListConverters.kt` | 单词不再是 JSON 列 |
| `logic/dao/WordsListDatabase.kt` | 合并进 `AppDatabase` |
| `logic/model/Word.kt` 中的 `Book`、`File`、`WordsList` | 由 `Node`/`NodeSummary`/`Word` 取代 |

---

## 4. `logic/Repository.kt`（重写）

```kotlin
object Repository {

    private val db by lazy { AppDatabase.getDatabase(MyApplication.context) }
    private val nodeDao by lazy { db.nodeDao() }
    private val wordDao by lazy { db.wordDao() }

    // ---- 目录节点 ----
    suspend fun children(parentId: Long) = nodeDao.children(parentId)
    suspend fun getNode(id: Long) = nodeDao.get(id)
    suspend fun nodeExists(id: Long) = nodeDao.exists(id)

    suspend fun createNode(parentId: Long, name: String, isFile: Boolean): Long =
        nodeDao.insert(Node(parentId = parentId, name = name, isFile = isFile))

    suspend fun renameNode(id: Long, name: String) = nodeDao.rename(id, name)

    /** 自引用外键级联：子树节点和其中全部单词一起删除 */
    suspend fun deleteNode(id: Long) = nodeDao.delete(id)

    // ---- 单词 ----
    suspend fun wordsOf(bookId: Long, onlyLiked: Boolean = false): List<Word> =
        if (onlyLiked) wordDao.likedOf(bookId) else wordDao.wordsOf(bookId)

    suspend fun insertWord(bookId: Long, word: Word): Word {
        val id = wordDao.insert(word.copy(id = 0, ownerId = bookId))
        return word.copy(id = id, ownerId = bookId)
    }

    suspend fun insertWords(bookId: Long, words: List<Word>): List<Word> = db.withTransaction {
        val ids = wordDao.insertAll(words.map { it.copy(id = 0, ownerId = bookId) })
        words.mapIndexed { index, word -> word.copy(id = ids[index], ownerId = bookId) }
    }

    suspend fun updateWord(word: Word) = wordDao.update(word)
    suspend fun setLike(id: Long, like: Boolean) = wordDao.setLike(id, like)
    suspend fun deleteWord(id: Long) = wordDao.delete(id)

    /** 整本替换：删除旧行 + 插入新行在同一事务内完成 */
    suspend fun replaceAll(bookId: Long, words: List<Word>): List<Word> = db.withTransaction {
        wordDao.deleteByOwner(bookId)
        val ids = wordDao.insertAll(words.map { it.copy(id = 0, ownerId = bookId) })
        words.mapIndexed { index, word -> word.copy(id = ids[index], ownerId = bookId) }
    }
}
```

删除的方法：`getBook`、`updateBookItem`、`insertBookItem`、`updateBookNameById`、`checkBookExist`、`deleteBookItemById`、`getAllWordsList`、`getWordsListById`、`updateWordsListById`、`loadPrimaryKey`、`savePrimaryKey`、`setChange`。

**原因与收益**

- 仓库层从"整本对象 CRUD + 手工主键"变成"节点行 + 单词行"的薄封装，与下层表结构一一对应，容易测试。
- 多步写只有 `insertWords`/`replaceAll` 两处，用 `withTransaction` 包住，失败时不会留下"删了一半"的书。
- `deleteNode` 只写一条语句，级联交给 SQLite，避免应用层递归与漏删。
- `PRIMARY_KEY`/`CHANGE_KEY` 与 `sharedPreferences` 依赖彻底消失，进页面不再全库扫描。

---

## 5. UI 层

### 5.1 `ui/person/BookViewModel.kt`

```kotlin
class BookViewModel(
    val dirId: Long,
    val name: String,
    val likeOrNot: Boolean
) : ViewModel() {

    private val _books = MutableLiveData<List<NodeSummary>>()
    val books: LiveData<List<NodeSummary>> get() = _books

    var isInitialized = false
    var searchMessage = ""

    fun loadBooks() {
        if (_books.value == null) reload()
    }

    fun reload() {
        viewModelScope.launch {
            _books.postValue(Repository.children(dirId))
        }
    }

    fun insertBookItem(name: String, isFile: Boolean) = viewModelScope.launch {
        Repository.createNode(dirId, name, isFile)
        reload()
    }

    fun updateBookItem(nodeId: Long, name: String) = viewModelScope.launch {
        Repository.renameNode(nodeId, name)
        reload()
    }

    fun deleteBookItem(nodeId: Long) = viewModelScope.launch {
        Repository.deleteNode(nodeId)
        reload()
    }

    fun setSearchMsg(search: String) {
        searchMessage = search
        _books.value = _books.value // 用同一份数据重新触发过滤
    }
}
```

删除 `booksValue`、`updateBooks()`、`refresh()` 中"把整个 Book 写回库"的逻辑。

**原因与收益**

- 新增一个目录项从"插书库 + 插词库 + 改父行 JSON + 写回"变成一条 `INSERT`。
- 改名从两次写（父目录 JSON + 子行）变成一条 `UPDATE`。
- 删除目录从"删自己、留下子树孤儿"变成一条级联 `DELETE`。
- 列表数据是查询快照，不再有"内存里的父目录与数据库不同步"的状态。

### 5.2 `ui/person/BookActivity.kt`

- 适配器回调参数类型 `File` → `NodeSummary`：`deleteBook(id: Long)`、`setBook(node: NodeSummary)`、`openBook(node: NodeSummary)`、`openItem(node: NodeSummary)`。
- 观察处改为 `adapter.updateBooks(it, viewModel.searchMessage)`（不再取 `filesList`）。
- `openItem` 仍按 `isFile` 决定进 `WordActivity` 还是下一层 `BookActivity`。
- Intent key（`book_id`/`book_name`/`like_or_not`）保持不变，导航无需改动。

**原因与收益**：只换数据类型，页面行为不变；目录名与词数来自同一次查询，不会出现打开后标题与列表不一致。

### 5.3 `ui/person/BookAdapter.kt`

```kotlin
private var books: List<NodeSummary> = emptyList()

fun updateBooks(updated: List<NodeSummary>, searchMessage: String) {
    books = if (searchMessage.isEmpty()) updated
            else updated.filter { it.name.contains(searchMessage, ignoreCase = true) }
    notifyDataSetChanged()
}
```

**原因与收益**

- 过滤只生成新列表，不碰 ViewModel 的数据源，避免"搜索后条目从内存消失"。
- 可选：在 `book_item` 里追加 `book.wordCount`，列表页即可展示每本书词数。

### 5.4 `ui/person/WordViewModel.kt`

```kotlin
class WordViewModel(
    val bookId: Long,
    val bookName: String,
    val likeOrNot: Boolean
) : ViewModel() {

    private val _wordsList = MutableLiveData<List<Word>>()
    val wordsList: LiveData<List<Word>> get() = _wordsList

    private val words = mutableListOf<Word>()
    var isInitialized = false
    var searchMessage = ""

    fun loadWords() {
        if (_wordsList.value == null) viewModelScope.launch {
            words.clear()
            words.addAll(Repository.wordsOf(bookId, onlyLiked = likeOrNot))
            publish()
        }
    }

    fun insertWord(word: Word) = viewModelScope.launch {
        words.add(Repository.insertWord(bookId, word))
        publish()
    }

    fun appendWords(list: List<Word>) = viewModelScope.launch {
        words.addAll(Repository.insertWords(bookId, list))
        publish()
    }

    fun replaceAllWords(list: List<Word>) = viewModelScope.launch {
        val saved = Repository.replaceAll(bookId, list)
        words.clear()
        words.addAll(saved)
        publish()
    }

    fun updateWord(word: Word) = viewModelScope.launch {
        Repository.updateWord(word)
        words.firstOrNull { it.id == word.id }?.let {
            it.word = word.word
            it.translate = word.translate
            it.like = word.like
        }
        publish()
    }

    fun deleteWord(id: Long) = viewModelScope.launch {
        Repository.deleteWord(id)
        words.removeIf { it.id == id }
        publish()
    }

    fun toggleLike(word: Word) = viewModelScope.launch {
        Repository.setLike(word.id, !word.like)
        word.like = !word.like
        publish()
    }

    private fun publish() {
        _wordsList.value = words.toMutableList()
    }
}
```

删除：`primaryKey`、`loadPrimaryKey()`、`calculatePrimaryKey()`、`savePrimaryKey()`、`setPrimaryChange()`、`isUpdate`、`isSetPrimaryKeyChange`、`saveWords()`、`IMMI_SAVE/PAUSE/STOP` 常量、注释掉的 `testTime` 代码块。

**原因与收益**

- 新增单词的 id 由插入语句返回，不再有 `-1` 初始值、负数 id、并发覆盖和 off-by-one 冲突。
- 增删改即时写库，进程被杀不丢；`onPause/onStop` 的"按词数决定何时保存"启发式整个消失。
- 每次发布给 UI 的是新列表副本，`WordAdapter` 再过滤也不会改到 ViewModel 的主数据。
- 收藏一个词只发出一条单行 UPDATE，不再是整本序列化。

### 5.5 `ui/person/WordActivity.kt`

- 删除 `viewModel.loadPrimaryKey()`。
- 删除 `onPause()` / `onStop()` 中的 `saveWords`、`savePrimaryKey`。
- 批量导入改为：

```kotlin
if (deleteAll) viewModel.replaceAllWords(wordsList)
else viewModel.appendWords(wordsList)
```

- 收藏按钮改为：

```kotlin
fun onLikeClick(word: Word) {
    viewModel.toggleLike(word)
}
```

- 新增/编辑回调继续调用 `viewModel.insertWord(...)` / `viewModel.updateWord(...)`，签名不变。
- 顺带修正新增回调读取的 key：`WordDialogActivity` 写入的是 `"like"`，新增处读 `"like_or_not"`，收藏页新增会丢 `like`。

**原因与收益**：批量导入从"逐条插入 + 每条全量刷新 + 主线程 O(n²)"变成一次事务批量插入；收藏/删除/编辑即时落库，不再依赖退出时机。

### 5.6 `ui/person/WordAdapter.kt`

```kotlin
private var words: List<Word> = emptyList()

fun updateWords(newWords: List<Word>, searchMessage: String) {
    words = newWords.filter {
        (!likeOrNot || it.like) &&
        (searchMessage.isEmpty() ||
            it.word.contains(searchMessage, ignoreCase = true) ||
            it.translate.contains(searchMessage, ignoreCase = true))
    }
    notifyDataSetChanged()
}
```

**原因与收益**：当前实现直接 `retainAll` 传进来的列表，而这个列表就是 `WordViewModel.words` 本身；搜索一次再退出，不匹配的单词会被写回数据库并永久丢失。改成"过滤生成新列表"可以彻底消除这个数据丢失问题。

### 5.7 `ui/home/MainViewModel.kt`

```kotlin
suspend fun loadWordsList() {
    words = Repository.wordsOf(bookId, onlyLiked = mode and MODE_LIKE != 0).toMutableList()
}
```

删除 `if (mode and MODE_LIKE != 0) words.retainAll { it.like }`。

**原因与收益**：收藏过滤下推 SQL，内存里保留的是完整数据，切换模式或后续重新加载不会被"过滤过的旧列表"污染；同时减少一次内存过滤。

> 注意：`inputWords` / `tips` 是在首次访问时按 `words.size` 固定长度创建的。如果后续增加"回到主界面时重新加载单词"（修复编辑后显示旧数据的问题），需要同时重建这两个缓存。

### 5.8 `ui/home/MainActivity.kt`

```kotlin
override fun onStart() {
    super.onStart()
    if (viewModel.bookId != -1L) {
        lifecycleScope.launch {
            if (!Repository.nodeExists(viewModel.bookId)) {
                viewModel.clearAll()
                intent.removeExtra("book_id")
                recreate()
            }
        }
    }
}
```

**原因与收益**：`checkBookExist` 从"书表 exists"变成"节点表 exists"，与新的目录结构一致；配合级联删除，被删目录下的书不会再被误判为存在。

可选（非本次必需）：在 `onStart` 里重新 `loadWordsList()`，修复从单词管理页改完词返回后主界面仍显示旧快照的问题。

### 5.9 `MyApplication.kt`

删除 `sharedPreferences` 字段与 `PREF` 常量（当前只被 `Repository` 的主键逻辑使用）。

**原因与收益**：主键改由 SQLite 管理后，应用不再持有"下一个可用 id"这种跨进程状态，少一处可能失同步的持久化数据。

---

## 6. `app/build.gradle.kts`（修改）

```kotlin
kapt {
    arguments {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}
```

同时把 `schemas/` 纳入版本库。

**原因与收益**：`exportSchema = true` 后可以生成并保留每个版本的建表 SQL，后续加字段/加表可以写可验证的 `Migration`，而不是靠 `fallbackToDestructiveMigration` 清库。

---

## 7. 数据迁移

旧数据分散在 `app_database`（v2，`booksNames` + JSON `filesList`）和 `words_list_database`（v1，`wordsList` + JSON `words`）两个文件里。两种做法：

### 方案 A（推荐，改动小）：新库 + 一次性导入

- 新库换一个文件名（例如 `word_memory.db`，version 1），`AppDatabase` 不再走迁移路径。
- 新增 `logic/LegacyImporter.kt`，在 `MyApplication.onCreate` 里用后台协程调用一次：

```kotlin
object LegacyImporter {
    fun importIfNeeded(context: Context) {
        val pref = context.getSharedPreferences("db_migration", Context.MODE_PRIVATE)
        if (pref.getBoolean("imported_v3", false)) return

        val oldDir = SQLiteDatabase.openDatabase(
            context.getDatabasePath("app_database").path, null, SQLiteDatabase.OPEN_READONLY
        )
        val oldWords = SQLiteDatabase.openDatabase(
            context.getDatabasePath("words_list_database").path, null, SQLiteDatabase.OPEN_READONLY
        )
        // 1. 读 booksNames：id/name/isFile 写入 node（parentId 先置 null）
        // 2. 再逐行解析 filesList JSON，UPDATE node SET parentId = 父 id WHERE id = 子 id
        // 3. 读 wordsList：逐本解析 words JSON，批量插入 word(ownerId = bookId, ...)
        // 4. 关闭两个旧库，deleteDatabase 两个旧文件
        pref.edit().putBoolean("imported_v3", true).apply()
    }
}
```

**好处**：不用在 `Migration` 里处理"另一个数据库文件"；旧库可以整体丢弃，导入逻辑可读、可单测。

### 方案 B：保留文件名 + `Migration(2, 3)`

- 建 `node` / `word` 表，复制 `booksNames`，用游标 + Gson 解析 `filesList` 回填 `parentId`。
- 单词在另一个库文件里，需要在迁移中 `ATTACH DATABASE '<dbDir>/words_list_database' AS old`，再逐行读 JSON 插入。

**好处**：沿用 Room 标准迁移流程，只有一个库文件；代价是迁移代码要处理 JSON 与跨库附加，较繁琐。

> 若旧数据可以丢弃（例如仅本地测试数据），直接删除两个旧库文件即可，但仍建议保留 schema 导出，避免以后再清库。

---

## 8. 实施顺序与验证

建议按依赖自底向上改：

1. `Node.kt` / `Word.kt` → `NodeDao` / `WordDao` → `AppDatabase`；
2. `Repository` 重写（此步完成前工程不可编译，属正常）；
3. `BookViewModel` / `WordViewModel` / `MainViewModel`；
4. `BookActivity` / `BookAdapter` / `WordActivity` / `WordAdapter` / `MainActivity`；
5. `MyApplication`、`build.gradle.kts`；
6. 迁移/导入；
7. 手工验证。

验证清单：

- 根目录进入、新建目录/文件、重命名、打开文件；
- 删除一个非空目录后，确认子节点与其单词都已消失（可用 `SELECT COUNT(*) FROM node` / `word` 检查）；
- 收藏/取消收藏后退出重进状态保持；
- 单词列表搜索后直接退出，确认数据未丢失；
- 批量导入、收藏页批量修改后，非收藏词仍在；
- 强制结束进程后重新进入，最近一次的增删改仍在；
- 旋转主界面不空白（与本次改造无关，但回归时一并确认）。

---

## 9. 不需要修改的类

| 类 | 说明 |
| --- | --- |
| `ui/person/BookDialogActivity.kt` | Intent key 不变，仍只收集名字与类型 |
| `ui/person/WordDialogActivity.kt` | 新增仍用 `id = -1` 作哨兵，由 `Repository.insertWord` 归一化成 0 |
| `ui/person/WordViewModelFactory.kt` | `WordViewModel` 构造参数签名不变 |
| `ui/person/ImportActivity.kt` | 只负责文本收集与返回 |
| `AdvanceMethod.kt` / `ImageStoreManager.kt` | 与数据库无关 |
| 布局、菜单、Manifest | 导航与视图结构不变 |

---

## 10. 收益汇总

| 维度 | 改造前 | 改造后 |
| --- | --- | --- |
| 收藏一个词 | 整本 JSON 序列化 + 写回（随词数线性增长） | 一行 `UPDATE` |
| 重命名 | 写父目录 JSON + 写子行，两次独立写入 | 一行 `UPDATE`，名字只存一份 |
| 新增单词 | 应用自己发号，可能重复/为负/竞态 | `INSERT` 返回自增 id |
| 进入单词页 | 可能全库扫描并反序列化所有书的单词 | 无主键逻辑，零次额外扫描 |
| 删除目录 | 只删自己，子树与单词变孤儿 | 一条 `DELETE` 级联子树与单词 |
| 批量导入 | 逐条整本写入 + 每条全量刷新，O(n²) | 单事务批量插入，O(n) |
| 收藏/搜索 | 在共享列表上 `retainAll`，退出即丢数据 | SQL 过滤或副本过滤，只读不破坏 |
| 一致性 | 双库无事务、无外键 | 单库 + 事务 + 外键 |
| 可查询性 | 只能整本反序列化后在内存过滤 | 索引查询、计数、排序、按条件筛选 |
| 升级 | `fallbackToDestructiveMigration` 清库 | 导出 schema，可写迁移 |
