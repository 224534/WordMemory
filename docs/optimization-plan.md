# WordMemory 优化改造详细方案

> 基线：分支 `rebuild-filesystem`，HEAD `fb9fd08`（已包含类 ext2 的 `books`/`words` 单库改造、离线迁移脚本 `database/convert_legacy_db.py` 与 7 个测试类）。
> 本文档只给出修改方案，不修改任何代码。文中行号均对应当前 HEAD；代码为示意实现，落地时可按实际编译结果微调。

## 0. 方案总览

| 编号 | 优先级 | 问题 | 主要落点 | 阶段 |
| --- | --- | --- | --- | --- |
| A1 | P0 | `WordAdapter.updateWords` 用 `retainAll` 原地裁剪 ViewModel 的 `words` 主数据 | `WordAdapter`、`WordViewModel`、`WordActivity` | A |
| A2 | P0 | `replaceWords` / `insertWordsList` 无事务，中途失败丢整本单词 | `Repository`、`WordViewModel` | A |
| A3 | P1 | 内存与数据库双数据源、并发写无顺序、失败无回滚与提示 | `WordViewModel`、`BookViewModel`、Activity | A |
| A4 | P1 | 根节点 `parentId=-1` 与自引用外键冲突，`onOpen` 存在失败风险 | `AppDatabase`、`BooksDao`、迁移脚本、测试 | A |
| A5 | P1 | 主界面旋转空白、收藏位重复翻转、翻页不保存输入、IO 改 UI、头像内存风险 | `MainActivity`、`MainViewModel`、`ImageStoreManager`、`AdvanceMethod` | A |
| A6 | P1 | 迁移仅在离线 Python 脚本中，App 内无升级路径；硬编码 identity hash | 新增迁移管理器与启动页、脚本更新 | A |
| B1 | P2 | “文件系统”模型命名与约束不完整（Book/isFile、无重名约束、无移动/统计） | `Word.kt`、`BooksDao`、`Repository` | B |
| B2 | P2 | 缺少 Flow/单一数据源，搜索/收藏过滤重复 | DAO、Repository、ViewModel | B |
| B3 | P2 | 状态恢复、导航与 Intent key 散乱、ViewModel 工厂手工创建 | `MainViewModel`、Intent 常量、页面路由 | B |
| B4 | P2 | schema 未导出、无 Migration/备份恢复/撤销删除 | `AppDatabase`、`build.gradle.kts`、新增备份模块 | B |
| C1 | P3 | 文件列表/目录浏览前端交互薄弱（无面包屑、无图标、无词数、删除无提示） | 布局、`BookActivity/BookViewModel/BookAdapter` | C |
| C2 | P3 | 新建/编辑对话框校验缺失、编辑仍显示类型单选 | `BookDialogActivity`、`WordDialogActivity`、布局 | C |
| C3 | P3 | 搜索依赖按钮、Adapter 过滤、无空状态与高亮 | `activity_word.xml`、`WordActivity`、`WordAdapter` | C |
| C4 | P3 | 背诵/默写页模式切换与布局固定高度、无障碍描述缺失 | `activity_main.xml`、`MainActivity` | C |
| C5 | P3 | 收藏页语义不清（仍浏览整棵树） | `BookActivity`、`BookViewModel`、新增收藏列表 | C |
| C6 | P3 | 导入格式用魔法串 `114514`、按钮命名与行为相反 | `ImportActivity`、`activity_import.xml`、`WordActivity` | C |
| C7 | P3 | 主题/深色适配、边到边 hack、30dp 小按钮、文案硬编码 | 布局、`themes.xml`、`colors.xml`、`strings.xml` | C |
| C8 | P3 | 头像全尺寸解码 + PNG 100%、IO 线程改 UI | `ImageStoreManager`、`AdvanceMethod`、`MainActivity` | C |
| D1 | P3 | 工程清理：无用依赖、kapt、版本不一致、缺少测试 | `build.gradle.kts`、`libs.versions.toml`、`src/test` | D |

落地顺序建议：**A（正确性止血）→ B（数据层与迁移产品化）→ C（前端交互与视觉）→ D（工程与测试）**。阶段 B 的 Flow 改造完成后，阶段 A 中部分临时同步逻辑（`Mutex`、手工刷新）可删除。

---

## 阶段 A：正确性与数据安全修复

### A1 取消 Adapter 对 ViewModel 源列表的原地修改（P0）

**现状**

- [WordViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordViewModel.kt#L23-L28)：`_wordsList` 发布的是内部 `private val words` 的同一实例；`refresh()`/`refreshIO()` 直接赋值/投递该实例（L115-L123）。
- [WordAdapter.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordAdapter.kt#L59-L69)：`updateWords()` 在 `like == true` 或 `searchMessage` 非空时执行 `newWords.retainAll { ... }`，原地修改的正是 `WordViewModel.words`。
- 结果：搜索一次后，内存主数据只剩匹配项；后续 [WordActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordActivity.kt#L140-L152) 的 `getWords()` 批量导入、`replaceWords` 等都基于被裁剪的列表；收藏页取消收藏也会把对象从共享列表移除。

**目标**

- ViewModel 内部维护完整快照 `allWords`，对外只发布不可变 `List<Word>`；`like` 与关键词过滤统一在 ViewModel 内完成。
- Adapter 只负责展示收到的列表，不做任何过滤或 `retainAll`。

**具体改动**

1. `app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordViewModel.kt`

> 下方片段为突出 A1 过滤逻辑的最小示意；`Repository` 的构造函数注入与 `repository` 字段按 A2/A3 落地。

```kotlin
class WordViewModel(
    private val repository: Repository,
    val bookId: Long,
    val bookName: String,
    val like: Boolean
) : ViewModel() {

    private val _wordsList = MutableLiveData<List<Word>>()
    val wordsList: LiveData<List<Word>> get() = _wordsList

    private val allWords = mutableListOf<Word>()
    private val writeMutex = Mutex() // 与 A3 共用

    var isInitialized = false
    var searchMessage = ""

    fun loadWords() {
        if (_wordsList.value != null) return
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = repository.getWords(bookId, false) // 总是加载整本，like 在本地过滤
            writeMutex.withLock {
                allWords.clear()
                allWords.addAll(loaded)
            }
            publish()
        }
    }

    /** 批量导入等需要“整本原始数据”时使用，不能被搜索/收藏过滤影响 */
    fun getAllWords(): List<Word> = synchronized(allWords) { allWords.toList() }

    fun setSearchMsg(search: String) {
        searchMessage = search
        publish()
    }

    private fun publish() {
        val keyword = searchMessage.trim()
        val snapshot = synchronized(allWords) { allWords.toList() }
        val display = snapshot.filter { w ->
            (!like || w.isLiked) && (
                keyword.isEmpty() ||
                    w.word.contains(keyword, ignoreCase = true) ||
                    w.translate.contains(keyword, ignoreCase = true)
                )
        }
        _wordsList.postValue(display)
    }
    // 其余写操作见 A2/A3，统一写库成功后更新 allWords，再 publish()
}
```

说明：
- 原先 `Repository.getWords(bookId, like)` 的 SQL 过滤保留给其他调用方，但本 ViewModel 统一加载整本再本地过滤，保证收藏页取消收藏后能立即从展示列表消失，同时不污染主数据。
- `getWords()` 原方法改名为 `getAllWords()` 并返回 `List<Word>`；同步修改 [WordActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordActivity.kt#L142-L143)：

```kotlin
val textNow = viewModel.getAllWords()
// 收藏模式原本就隐藏了批量导入入口，此处不再需要 filter { it.isLiked }
```

2. `app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordAdapter.kt`

```kotlin
class WordAdapter(
    private val onDeleteClick: (Long) -> Unit,
    private val onLikeClick: (Long, Boolean) -> Unit,
    private val onSetClick: (Word) -> Unit
) : RecyclerView.Adapter<WordAdapter.ViewHolder>() {

    private var words: List<Word> = emptyList()

    fun updateWords(newWords: List<Word>) {
        words = newWords
        notifyDataSetChanged()
    }
    // 删除原 like 参数及 updateWords 中的 retainAll 逻辑
}
```

3. `WordActivity.kt`：构造 Adapter 时去掉 `like = viewModel.like`；观察处改为：

```kotlin
viewModel.wordsList.observe(this) { words ->
    adapter.updateWords(words)
}
```

`searchBtn` 仍调用 `viewModel.setSearchMsg(search)`，后续 C3 再改为实时防抖。

4. `BookAdapter` 目前 [BookAdapter.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookAdapter.kt#L62-L68) 已用 `filter` 生成新列表，无原地副作用；阶段 B 将把搜索下推到 `BookViewModel`，Adapter 同样只接收已过滤列表。

**测试（新增 `WordViewModelTest.kt` 与 Adapter 单测）**

- 搜索过滤后，`viewModel.getAllWords()` 仍包含全部单词；清空搜索后展示列表恢复。
- 收藏模式下取消收藏：展示列表减少，但 `allWords` 与数据库记录仍存在。
- 搜索状态下批量读取 `getAllWords()` 得到完整列表。
- `WordAdapter.updateWords(source)` 后断言 `source` 内容未变化。

---

### A2 批量替换/批量插入事务化（P0）

**现状**

- [Repository.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/Repository.kt#L32-L47) 的 `insertWordsList` 只是直接调用 DAO；[WordViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordViewModel.kt#L94-L107) 的 `replaceWords` 先 `deleteByOwner` 再 `insertWordsList`，两步不在同一事务。
- 删除成功后插入失败、进程被杀、磁盘满等情况会导致整本单词被清空。

**目标**

- 所有多语句写操作在同一个 Room 事务中完成；`replaceWords` 合并为 Repository 单个方法；失败自动回滚。

**具体改动**

1. `logic/Repository.kt` 改为可注入 `AppDatabase` 的类（为 A2/A3 测试与 B2 Flow 做准备）：

```kotlin
class Repository(private val db: AppDatabase) {

    private val booksDao = db.booksDao()
    private val wordsDao = db.wordsDao()

    // ---- 单词本 ----
    suspend fun insertBook(book: Book): Long = booksDao.insertBook(book)
    suspend fun renameBook(id: Long, name: String) = booksDao.renameBook(id, name)
    suspend fun deleteBook(id: Long) = booksDao.deleteBook(id)
    suspend fun getBooksFromDir(parentId: Long) = booksDao.getBooksFromDir(parentId)
    suspend fun checkBookExist(id: Long) = booksDao.checkBookExist(id)

    // ---- 单词 ----
    suspend fun insertWord(word: Word): Long = wordsDao.insertWord(word)

    suspend fun insertWordsList(wordsList: List<Word>): List<Long> = db.withTransaction {
        wordsDao.insertWordsList(wordsList)
    }

    suspend fun updateWord(word: Word) = wordsDao.updateWord(word)
    suspend fun setLike(id: Long, isLiked: Boolean) = wordsDao.setLike(id, isLiked)
    suspend fun deleteWord(id: Long) = wordsDao.deleteWord(id)

    /** 整本替换：删除与插入在同一事务，失败自动回滚；返回新插入的 id */
    suspend fun replaceWords(ownerId: Long, wordsList: List<Word>): List<Long> = db.withTransaction {
        wordsDao.deleteByOwner(ownerId)
        wordsDao.insertWordsList(wordsList)
    }

    suspend fun getWords(ownerId: Long, like: Boolean): MutableList<Word> =
        if (like) wordsDao.getLikedWordsFromBook(ownerId) else wordsDao.getWordsFromBook(ownerId)

    companion object {
        @Volatile
        private var instance: Repository? = null

        fun getInstance(context: Context): Repository = instance ?: synchronized(this) {
            instance ?: Repository(AppDatabase.getDatabase(context)).also { instance = it }
        }
    }
}
```

> 引入 `androidx.room.withTransaction` 来自已声明的 `room-ktx:2.7.2`，无需新增依赖。`deleteByOwner` 不再对外暴露，避免调用方拆开事务。

2. 更新所有 `Repository.xxx` 静态调用点：
- `WordViewModel`、`BookViewModel`、`MainViewModel` 改为构造函数注入 `Repository`；
- [WordViewModelFactory.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordViewModelFactory.kt#L6-L15) 增加 `repository` 参数；
- [MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L390-L402) 的 `onStart` 检查改为 `ViewModel` 暴露的方法（避免 Activity 直接访问数据层）；
- 测试中用 `Room.inMemoryDatabaseBuilder` 创建 `Repository(db)`，无需全局 `MyApplication.context`。

3. `WordViewModel.replaceWords` / `insertWordsList` 改为调用单个 Repository 方法（结合 A3 的写锁与错误事件）：

```kotlin
fun replaceWords(wordsList: List<Word>) = mutate {
    val saved = repository.replaceWords(bookId, wordsList)
    synchronized(allWords) {
        allWords.clear()
        allWords.addAll(saved.mapIndexed { i, id ->
            wordsList[i].copy(id = id, ownerId = bookId)
        })
    }
    publish()
}

fun insertWordsList(wordsList: List<Word>) = mutate {
    val ids = repository.insertWordsList(wordsList.map { it.copy(id = 0, ownerId = bookId) })
    synchronized(allWords) {
        allWords.addAll(wordsList.mapIndexed { i, w -> w.copy(id = ids[i], ownerId = bookId) })
    }
    publish()
}
```

**测试（`RepositoryTransactionTest.kt`）**

- `replaceWords` 成功时旧词全部被替换且返回的 id 与插入顺序一致。
- 构造失败场景（如 `ownerId` 指向不存在的 book 触发外键失败）调用 `replaceWords`，断言抛出异常后原单词仍完整存在（事务回滚）。
- `insertWordsList` 中混入非法 `ownerId` 时整批回滚、一条都不插入。

---

### A3 单写者、写库优先与错误反馈（P1）

**现状**

- [WordViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordViewModel.kt#L50-L92)、[BookViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookViewModel.kt#L37-L65) 都在 `launch(Dispatchers.IO)` 中先改内存、`postValue`，再写数据库；每次操作一个独立协程，没有顺序保证，数据库异常被吞掉。
- `BookViewModel.renameBookItem` 内存已改名但数据库可能失败；`deleteBookItem` 内存已移除但库中仍在。
- 多个协程并发修改同一个 `MutableList`，存在 `ConcurrentModificationException` 与数据错乱风险。

**目标**

- 所有写操作经过同一个写入串行化入口；先写库，成功后再更新内存/发布；失败时内存不变，并通过一次性事件告知 UI。
- 阶段 A 用 `Mutex` + `SharedFlow<UiEvent>` 过渡；阶段 B 改为 Room `Flow` 后，内存同步逻辑可删除。

**具体改动**

1. 新增 `app/src/main/java/com/sunnyweather/wordmemory/ui/common/UiEvent.kt`：

```kotlin
package com.sunnyweather.wordmemory.ui.common

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
}
```

2. `WordViewModel` 增加统一写入口：

```kotlin
private val writeMutex = Mutex()
private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 4)
val events: SharedFlow<UiEvent> = _events.asSharedFlow()

private fun mutate(block: suspend () -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        writeMutex.withLock {
            try {
                block()
            } catch (e: Exception) {
                _events.tryEmit(UiEvent.Message("操作失败：${e.message ?: "未知错误"}"))
            }
        }
    }
}

fun deleteWord(id: Long) = mutate {
    repository.deleteWord(id)
    synchronized(allWords) { allWords.removeAll { it.id == id } }
    publish()
}

fun updateWord(word: Word) = mutate {
    repository.updateWord(word)
    synchronized(allWords) {
        val target = allWords.firstOrNull { it.id == word.id }
        target?.apply {
            this.word = word.word
            this.translate = word.translate
            this.isLiked = word.isLiked
        }
    }
    publish()
}

fun setLike(id: Long, isLiked: Boolean) = mutate {
    repository.setLike(id, isLiked)
    synchronized(allWords) {
        allWords.firstOrNull { it.id == id }?.isLiked = isLiked
    }
    publish()
}

fun insertWord(word: String, translate: String, isLiked: Boolean) = mutate {
    val id = repository.insertWord(Word(0, bookId, word, translate, isLiked))
    synchronized(allWords) { allWords.add(Word(id, bookId, word, translate, isLiked)) }
    publish()
}
```

3. `BookViewModel` 同样改造：删除 `loadBooks` 之外的内存先行逻辑，保留 `booksList` 作为阶段 A 缓存但所有写先落库：

```kotlin
private val writeMutex = Mutex()
private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 4)
val events: SharedFlow<UiEvent> = _events.asSharedFlow()

private fun mutate(block: suspend () -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        writeMutex.withLock {
            try {
                block()
                refreshIO() // 或直接重新查询 Repository.getBooksFromDir(parentId)
            } catch (e: Exception) {
                _events.tryEmit(UiEvent.Message("操作失败：${e.message ?: "未知错误"}"))
            }
        }
    }
}

fun insertBookItem(name: String, isFile: Boolean) = mutate {
    repository.insertBook(Book(0, parentId, name.trim(), isFile))
}

fun renameBookItem(id: Long, name: String) = mutate {
    repository.renameBook(id, name.trim())
    booksList.firstOrNull { it.id == id }?.name = name.trim()
}

fun deleteBookItem(id: Long) = mutate {
    repository.deleteBook(id)
    booksList.removeAll { it.id == id }
}
```

> 注意：上述代码中 `booksList` 的修改也应在 `writeMutex` 内，避免与 `refreshIO` 并发；`publish` 统一使用 `booksList.toList()` 副本。

4. 各 Activity 收集错误事件（`BookActivity`、`WordActivity`，后续 `MainActivity`）：

```kotlin
lifecycleScope.launch {
    repeatOnLifecycle(Lifecycle.State.STARTED) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Message -> event.text.makeToast(tag = MyApplication.ERROR_TAG)
            }
        }
    }
}
```

需要补充依赖 `androidx.lifecycle:lifecycle-runtime-ktx:2.9.1`（当前只有 livedata-ktx 2.2.0 和 viewmodel-ktx 2.9.1，见 [build.gradle.kts](file:///d:/Android%20Studio/projects/WordMemory/app/build.gradle.kts#L61-L62)），并在 `MyApplication` 增加 `ERROR_TAG` 常量（配合 C7 的 Toast 限流修复）。

**测试**

- `WordViewModelTest`：模拟 Repository 抛异常（使用 fake 或内存库约束失败），断言内存列表不变、`events` 收到 `Message`。
- 并发调用 `setLike`/`deleteWord` 多次，断言最终内存与数据库一致且无异常。

---

### A4 根节点与自引用外键冲突（P1）

**现状**

- [AppDatabase.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/dao/AppDatabase.kt#L36-L47)：`onCreate` / `onOpen` 执行 `insert ... values (0, -1, '根目录', 0)`。
- [Word.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/model/Word.kt#L9-L24) 的 `books` 有自引用外键 `ForeignKey(Book::class, ["id"], ["parentId"], onDelete = CASCADE)`，`-1` 不存在于 `books`，依赖“建表/onCreate 时外键尚未开启”的时序；`onOpen` 时外键已开启，`insert or ignore` 可能抛 `SQLiteConstraintException`。
- [convert_legacy_db.py](file:///d:/Android%20Studio/projects/WordMemory/database/convert_legacy_db.py#L153-L164) 也因此需要在插入根节点时临时 `PRAGMA foreign_keys = OFF`。
- 测试 [BooksDaoTest.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/test/java/com/sunnyweather/wordmemory/logic/dao/BooksDaoTest.kt#L33-L38) 自建回调插 `-1` 根，未覆盖生产 `onOpen`。

**目标**

- 根节点在任何时刻都满足外键约束，不再依赖关闭外键的时序技巧。
- 推荐最小改动方案 A：根节点 `parentId = 0`（自引用），查询子项时排除根自身；若后续做模型重构，可改为方案 B（`parentId: Long?`，根为 `NULL`）。

**具体改动（方案 A，推荐立即做）**

1. `logic/dao/AppDatabase.kt`

```kotlin
@Database(version = 4, entities = [Book::class, Word::class], exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    // ...
    return Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "app_database")
        .addMigrations(MIGRATION_3_4)
        .addCallback(RootCallBack)
        .build().apply { instance = this }
}

object MIGRATION_3_4 : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 旧版根节点 parentId=-1 修正为自引用 0
        db.execSQL("UPDATE books SET parentId = 0 WHERE id = 0 AND parentId = -1")
    }
}

private object RootCallBack : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        db.execSQL("insert or ignore into books (id, parentId, name, isFile) VALUES (0, 0, '根目录', 0)")
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("UPDATE books SET parentId = 0 WHERE id = 0 AND parentId = -1")
        db.execSQL("insert or ignore into books (id, parentId, name, isFile) VALUES (0, 0, '根目录', 0)")
    }
}
```

2. [BooksDao.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/dao/BooksDao.kt#L20-L26)：查询子项时排除根节点自身；删除语句保护根节点：

```kotlin
@Query("""
    select b.id as id, b.parentId as parentId, b.name as name, b.isFile as isFile
    from books b
    where b.parentId = :parentId and b.id != 0
    order by b.id
""")
suspend fun getBooksFromDir(parentId: Long): MutableList<Book>

@Query("delete from books where id = :id and id != 0")
suspend fun deleteBook(id: Long)
```

3. [convert_legacy_db.py](file:///d:/Android%20Studio/projects/WordMemory/database/convert_legacy_db.py)：
- `ROOT_PARENT_ID = 0`，根节点插入改为 `(0, 0, '根目录', 0)`；
- 移除 `PRAGMA foreign_keys = OFF` 的临时规避（可用 `PRAGMA foreign_keys = ON` 后直接插入自引用根）；
- `ROOM_VERSION = 4`，`IDENTITY_HASH` 需在 schema 导出后从生成的 `AppDatabase_Impl.java` 重新获取（见 B4/A6）；
- `verify()` 内根节点期望值同步改为 `(0, 0, '根目录', 0)`，并增加 `PRAGMA foreign_key_check` 应为空的断言。

4. 测试更新：`BooksDaoTest` / `WordsDaoTest` 的 `setUp` 根插入改为 `(0, 0, ...)`；新增用例：
- 根节点插入后 `PRAGMA foreign_key_check` 无违规；
- `getBooksFromDir(0)` 不包含根节点自身；
- `deleteBook(0)` 不删除根节点；
- 使用生产 `RootCallBack` 构建数据库并触发 `onOpen` 不抛异常（Robolectric 下显式执行 `PRAGMA foreign_keys = ON` 验证）。

**方案 B（后续模型重构时采用）**

若后续执行 B1 的 `Node` 重构，建议把 `parentId` 改为可空 `Long?`，根节点为 `NULL`，外键允许 `NULL`，查询 `getBooksFromDir(0)` 仍按 `parentId = :parentId` 不受影响（根 `NULL` 不会出现在 0 号目录下）；届时需要通过新的 schema 版本重建 `books`→`nodes` 表并写迁移测试。

---

### A5 主界面与图片相关旧缺陷修复（P1）

#### A5.1 旋转后主界面空白、收藏位重复翻转、状态恢复

**现状**

- [MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L120-L149)：UI 初始化包在 `if (!viewModel.isInitialized)` 内，旋转后 ViewModel 存活（`isInitialized = true`），但视图被重建，按钮被隐藏且 `setMainText()` 不再执行 → 空白。
- [MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L125-L127)：每次 `onCreate` 都执行 `viewModel.mode = viewModel.mode xor MODE_LIKE`，旋转一次收藏位翻转一次。
- [MainViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainViewModel.kt#L26-L31)：`inputWords`/`tips` 用 `lazy` 按首次访问时的 `words.size` 定长创建；若先 `clearAll()` 触碰后再加载，长度与单词数不一致。

**目标**

- 配置变更/重建后无条件按 ViewModel 状态渲染；模式仅首次根据 Intent 初始化；输入缓存与单词列表同步调整长度。

**具体改动**

1. `MainViewModel.kt`：

```kotlin
class MainViewModel(private val repository: Repository) : ViewModel() {

    var configured = false
    var isLoaded = false
    var clearEdit = false

    var bookId = -1L
    var bookName = ""
    var title = ""
    var mode = 0
    var positionNow = 0

    var words = mutableListOf<Word>()
    var wordsShow = mutableListOf<Word>()

    val inputWords = mutableListOf<String>()
    val tips = mutableListOf<Tip>()

    /** 只在首次创建 ViewModel 时调用，旋转时 ViewModel 存活不会再执行 */
    fun configureIfNeeded(bookId: Long, bookName: String, onlyLiked: Boolean) {
        if (configured) return
        configured = true
        this.bookId = bookId
        this.bookName = bookName
        this.mode = if (onlyLiked) MODE_LIKE else 0
    }

    fun setWords(loaded: List<Word>) {
        words = loaded.toMutableList()
        inputWords.clear()
        inputWords.addAll(List(words.size) { "" })
        tips.clear()
        tips.addAll(List(words.size) { Tip("", 0) })
        if (positionNow !in words.indices) positionNow = 0
    }

    suspend fun loadWordsList() {
        val loaded = repository.getWords(bookId, false)
        setWords(loaded.filter { mode and MODE_LIKE == 0 || it.isLiked })
    }

    fun setWordsShow() {
        wordsShow = if (mode and MODE_RANDOM != 0) words.shuffled().toMutableList()
                    else words.toMutableList()
    }

    fun clearChangeable() {
        if (words.isNotEmpty()) {
            positionNow = 0
            inputWords.replaceAll { "" }
            tips.replaceAll { Tip("", 0) }
        }
    }

    fun clearAll() {
        configured = false
        isLoaded = false
        clearEdit = false
        bookId = -1L
        bookName = ""
        title = ""
        words.clear()
        wordsShow.clear()
        inputWords.clear()
        tips.clear()
        mode = 0
        positionNow = 0
    }
}
```

> `loadWordsList()` 与 `MODE_LIKE` 的引用：`MainViewModel` 当前导入 `MainActivity.Companion.MODE_LIKE`，保持不变即可。测试 `MainViewModelTest` 需同步改为 `MainViewModel(repository)` 并在 `fillWords` 后调用 `viewModel.setWords(...)`（原测试直接操作 `words` 的可保留，但 `inputWords/tips` 长度用例改为调用 `setWords`）。

2. `MainActivity.kt` 重构入口与渲染：

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContentView(R.layout.activity_main)
    bindViews()
    setupToolbarAndDrawer()
    setupEvents()

    val bookId = intent.getLongExtra(IntentKeys.BOOK_ID, MyApplication.BOOK_NOT_ENOUGH)
    viewModel.configureIfNeeded(
        bookId,
        intent.getStringExtra(IntentKeys.BOOK_NAME) ?: "",
        intent.getBooleanExtra(IntentKeys.LIKE, false)
    )
    if (bookId == MyApplication.BOOK_NOT_ENOUGH) {
        translate.text = "打开一个文件"
        return
    }
    if (viewModel.isLoaded) {
        renderMainUi()
    } else {
        lifecycleScope.launch {
            viewModel.loadWordsList()
            viewModel.setWordsShow()
            viewModel.isLoaded = true
            renderMainUi()
        }
    }
}

private fun renderMainUi() {
    setTitle()
    setModeText()
    val hasWords = viewModel.wordsShow.isNotEmpty()
    last.visibility = if (hasWords) View.VISIBLE else View.INVISIBLE
    next.visibility = if (hasWords) View.VISIBLE else View.INVISIBLE
    first.visibility = if (hasWords) View.VISIBLE else View.INVISIBLE
    placeLayout.visibility = if (hasWords) View.VISIBLE else View.INVISIBLE
    if (hasWords) {
        setMainText()
        wordEdit.isSaveEnabled = true
    } else {
        translate.text = "这里需要你的单词"
    }
}
```

- `bindViews()` 统一 `findViewById`；`setupToolbarAndDrawer()` 处理 Toolbar、Drawer、头像加载；`setupEvents()` 一次性注册导航菜单、图片选择、按钮监听，避免在 `setMainText()` 里重复注册。
- 删除 `loadMainUI()`/`loadSubMainUIAndData()` 的初始化拆分与 `isInitialized` 判断；`reSetWordsShow()` 保留但内部只负责 `setTitle/setWordsShow/setMainText`。

3. 收藏位与标题：`setTitle()` 依据 `viewModel.mode and MODE_LIKE != 0` 拼接“（收藏）”；`onCreateOptionsMenu` 保持不变。

4. 输入缓存随词数：修改 `setMainText()`/`setItemText()`/`setTextToWrite()`/`saveInputAndTips()` 使用 `viewModel.inputWords` 与 `viewModel.tips`，并在访问前保证 `positionNow in viewModel.wordsShow.indices`；`clearAll()` 后的 Activity 重建（`onStart` 检查不存在）会重新走 `configureIfNeeded` 与加载。

#### A5.2 翻页/跳转前不保存输入、输入状态跟随位置

**现状**

- [MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L256-L318)：`first`/`last`/`next`/`goTo` 直接改变 `positionNow` 并 `setItemText()`，没有先保存当前编辑框内容与提示；`finish` 才调用 `saveInputAndTips()`。

**具体改动**

1. 在 `setupEvents()` 为 `wordEdit` 注册一次监听（使用 `core-ktx` 的 `doAfterTextChanged`）：

```kotlin
wordEdit.doAfterTextChanged { editable ->
    if (viewModel.mode and MODE_MEMORY != 0 &&
        viewModel.positionNow in viewModel.inputWords.indices) {
        viewModel.inputWords[viewModel.positionNow] = editable?.toString()?.trim().orEmpty()
    }
}
```

2. `finish` 判题逻辑保留但读取 `viewModel.inputWords[positionNow]`（或当前编辑框），无论正确/错误都更新 `tips[positionNow]`；切页前增加兜底保存：

```kotlin
private fun moveTo(position: Int) {
    if (viewModel.mode and MODE_MEMORY != 0) saveInputAndTips()
    viewModel.positionNow = position
    setItemText(position)
}
```

将 `first`/`last`/`next`/`goTo` 中的位置修改与 `setItemText` 统一替换为 `moveTo(...)`。模式切换菜单 `memoryOrNot`/`randomOrNot` 也先 `saveInputAndTips()` 再 `clearChangeable()`。

3. `setTextToWrite`、`setItemText` 等改为读取字段缓存或 `bindViews` 中的字段，不再每次 `findViewById`。

#### A5.3 后台线程修改 View

**现状**：[MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L157-L167) 在 `lifecycleScope.launch(Dispatchers.IO)` 内执行 `tip.visibility = View.INVISIBLE`。

**具体改动**：

```kotlin
val headImageResultLauncher = getResultLauncher { data ->
    data.data?.let { uri ->
        Glide.with(this@MainActivity).load(uri).into(headImage)
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val bitmap = getBitmapFromUri(uri) ?: return@withContext false
                ImageStoreManager.saveImage(this@MainActivity, bitmap, imageName)
            }
            if (saved) tip.visibility = View.INVISIBLE
        }
    }
}
```

#### A5.4 头像全尺寸解码与 PNG 100%

**现状**：[AdvanceMethod.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/AdvanceMethod.kt#L34-L36) 直接 `BitmapFactory.decodeFileDescriptor`；[ImageStoreManager.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/ImageStoreManager.kt#L14-L48) 以 PNG 100% 原尺寸写盘、读回时再全尺寸解码。

**具体改动**：

1. `AdvanceMethod.kt` 新增采样解码：

```kotlin
fun getSampledBitmapFromUri(uri: Uri, maxSize: Int = 1024): Bitmap? {
    val resolver = MyApplication.context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    var sample = 1
    while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}
```

2. `ImageStoreManager.kt`：
- `saveImage` 改为先缩放（最大边 1024）后以 JPEG 质量 85 保存，文件名为 `${imageName}.jpg`（或保持 `imageName` 但统一 JPEG 内容；建议扩展名 `.jpg` 并更新调用方与读取逻辑）；
- 移除 `loadImage()` 的全尺寸解码，改为 `fun getImageFile(context, imageName): File?`，由 Glide 直接从文件加载：

```kotlin
fun saveImage(context: Context, bitmap: Bitmap, imageName: String): Boolean =
    try {
        val dir = File(context.filesDir, IMAGE_FILE).apply { if (!exists()) mkdirs() }
        val scaled = scaleDown(bitmap, 1024)
        FileOutputStream(File(dir, "$imageName.jpg")).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        if (scaled !== bitmap) scaled.recycle()
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
```

3. `MainActivity` 加载头像改为 `Glide.with(this).load(ImageStoreManager.getImageFile(this, imageName)).into(headImage)`，不再在 `withContext(IO)` 中解码整张 Bitmap；若不存在显示 `tip`。

---

### A6 App 内旧数据迁移（P1）

**现状**

- [convert_legacy_db.py](file:///d:/Android%20Studio/projects/WordMemory/database/convert_legacy_db.py) 只离线生成 `database/converted/app_database`，需要研发手动拷贝到设备；普通用户从 `main` 升级时无法完成迁移。
- 旧版 `main` 使用两个数据库：`app_database`（version 1，表 `booksNames`）与 `words_list_database`（version 1，表 `wordsList`，`words` 列为 Gson JSON 数组）；新版使用同名 `app_database` 文件但版本 3/4、表 `books`/`words`。若新版直接调用 `AppDatabase.getDatabase()`，Room 会因找不到 1→N 迁移而抛出 `IllegalStateException`（当前无 `fallbackToDestructiveMigration`）。
- 迁移校验依赖硬编码 `IDENTITY_HASH`（脚本 L44-L45）。

**目标**

- 应用启动时在任何 Room 打开之前检测旧库，自动完成迁移、校验、备份与失败回滚；对用户可感知进度/错误；重复启动幂等。

**具体改动**

1. 新增 `app/src/main/java/com/sunnyweather/wordmemory/logic/migration/LegacyMigrationManager.kt`，核心流程：

```kotlin
sealed interface MigrationResult {
    data object None : MigrationResult
    data class Success(val books: Int, val words: Int) : MigrationResult
    data class Failure(val message: String, val cause: Throwable? = null) : MigrationResult
}

object LegacyMigrationManager {
    private const val PREFS = "db_migration"
    private const val KEY_DONE = "legacy_import_done"
    private const val NEW_DB = "app_database"
    private const val LEGACY_WORDS_DB = "words_list_database"
    private const val BACKUP_SUFFIX = ".legacy_backup"

    suspend fun migrateIfNeeded(context: Context): MigrationResult = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) {
            cleanupBackups(context)
            return@withContext MigrationResult.None
        }
        val appDbFile = context.getDatabasePath(NEW_DB)
        val wordsDbFile = context.getDatabasePath(LEGACY_WORDS_DB)
        val hasLegacy = (appDbFile.exists() && hasTable(appDbFile, "booksNames")) || wordsDbFile.exists()
        if (!hasLegacy) {
            prefs.edit().putBoolean(KEY_DONE, true).apply()
            return@withContext MigrationResult.None
        }

        val workDir = File(context.cacheDir, "legacy_migration").apply {
            deleteRecursively(); mkdirs()
        }
        val oldBooksCopy = copyWithSidecars(appDbFile, File(workDir, "old_books.db"))
        val oldWordsCopy = copyWithSidecars(wordsDbFile, File(workDir, "old_words.db"))

        return@withContext try {
            val legacyBooks = readLegacyBooks(oldBooksCopy)      // List<Pair<Long, String>>
            val legacyWords = readLegacyWords(oldWordsCopy)      // Map<Long, List<LegacyWord>>
            backupOriginals(context, appDbFile, wordsDbFile)     // 重命名为 *.legacy_backup

            val db = AppDatabase.getDatabase(context)            // 此时旧文件已让位，Room 全新建库
            var insertedBooks = 0
            var insertedWords = 0
            db.withTransaction {
                val booksDao = db.booksDao()
                val wordsDao = db.wordsDao()
                val idMap = mutableMapOf<Long, Long>()
                for ((oldId, name) in legacyBooks) {
                    val newId = booksDao.insertBook(Book(0, 0L, name, true))
                    idMap[oldId] = newId
                    insertedBooks++
                }
                // 旧库存在但 booksNames 没有对应书时，创建恢复文件避免丢词
                for ((oldId, words) in legacyWords) {
                    if (words.isEmpty()) continue
                    val newOwnerId = idMap[oldId] ?: run {
                        val id = booksDao.insertBook(Book(0, 0L, "未关联单词_$oldId", true))
                        idMap[oldId] = id; insertedBooks++; id
                    }
                    val newWords = words.map { Word(0, newOwnerId, it.word, it.translate, it.isLiked) }
                    wordsDao.insertWordsList(newWords)
                    insertedWords += newWords.size
                }
            }
            verifyMigration(db, legacyBooks, legacyWords)
            prefs.edit()
                .putBoolean(KEY_DONE, true)
                .putInt("migrated_books", insertedBooks)
                .putInt("migrated_words", insertedWords)
                .putLong("migrated_at", System.currentTimeMillis())
                .apply()
            deleteOriginals(context) // 校验通过后删除 .legacy_backup，可选保留一份
            workDir.deleteRecursively()
            MigrationResult.Success(insertedBooks, insertedWords)
        } catch (e: Exception) {
            // 失败：清理新建的一半数据库并还原旧库，保证下次可重试
            restoreOriginals(context)
            MigrationResult.Failure("数据迁移失败：${e.message ?: "未知错误"}", e)
        }
    }
}
```

实现细节要求：
- `copyWithSidecars()` 同时复制 `db`、`db-wal`、`db-shm`，避免 WAL 中未 checkpoint 的最新数据丢失；
- `hasTable(dbFile, table)` 用只读 `SQLiteDatabase.openDatabase(...).rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", ...)`；注意旧库若已损坏返回 false；
- `readLegacyBooks` 查询 `booksNames(id, name) ORDER BY id`；`readLegacyWords` 查询 `wordsList(bookId, words) ORDER BY bookId`，用 Android 内置 `org.json.JSONArray/JSONObject` 解析 `word`、`translate`、`like`，无需额外依赖；
- `backupOriginals`：将原 `app_database`/`-wal`/`-shm`、`words_list_database`/`-wal`/`-shm` 重命名加 `.legacy_backup` 后缀；原文件不存在则跳过；
- `restoreOriginals`：若新建 `app_database*` 存在先 `context.deleteDatabase(NEW_DB)`（并删除 `-wal`/`-shm`），再把 `.legacy_backup` 改回原名；注意 `AppDatabase` 若已持有连接需先 `db.close()` 并清空单例，因此失败路径应在打开新库前完成所有失败检测，或提供 `AppDatabase.reset()`；
- `verifyMigration`：比对旧书数量/每本词数/单词总数、抽查首尾顺序；校验失败抛异常触发 `withTransaction` 回滚与恢复；
- 事务中若 `wordsList` 为空但旧书存在，也应保留空文件节点（与旧 app 行为一致）；
- 幂等：完成后 `KEY_DONE=true`，后续直接返回 `None`；若用户清除应用数据则无旧库，同样标记完成；
- 旧头像位于 `filesDir/app_images/`，同一应用升级时自然保留；若离线替换新库需另行拷贝。

2. 新增启动页（推荐，解决“迁移必须先于 Repository 初始化”的问题）：
   - `app/src/main/java/com/sunnyweather/wordmemory/ui/startup/StartupActivity.kt`，简单布局显示“正在检查数据…”与错误/重试按钮；
   - `AndroidManifest.xml` 把 `android.intent.action.MAIN` 从 [MainActivity](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/AndroidManifest.xml#L41-L49) 移到 `StartupActivity`（设置 `android:exported="true"`）；
   - `StartupActivity.onCreate` 使用 `lifecycleScope.launch` 调用 `LegacyMigrationManager.migrateIfNeeded(this)`：
     - `None` / `Success`：启动 `MainActivity` 并 `finish()`；
     - `Failure`：显示错误与“重试 / 清空旧数据并继续”按钮；重试重新调用迁移（旧库已还原），清空则删除旧库并标记 `KEY_DONE=true` 后进入主界面；
   - 确保 `Repository` 不在 `Application.onCreate` 中提前初始化（当前 `Repository` 是 `object`，改为 A2 的类 + 懒加载单例后天然满足；`MainActivity` 启动时才首次访问 `AppDatabase`）。

3. `convert_legacy_db.py` 更新：保留作为开发/离线批量工具，但文档注明“用户升级走 App 内迁移，脚本仅用于本地数据转换”；同步 A4 的根节点 `parentId=0`、版本号与重新获取的 `IDENTITY_HASH`（在 Room 编译后从 `app/build/generated/source/kapt/debug/.../AppDatabase_Impl.java` 的 `identityHash` 读取，或从导出的 `schemas/.../4.json` 获取后更新脚本常量）。

**测试（`LegacyMigrationTest.kt`，Robolectric）**

- 构造旧版 `app_database`（`booksNames` 两本书）+ `words_list_database`（含 JSON 单词，故意打乱字段顺序/含 `like`），执行迁移后断言新库 `books` 数量（含根）= 3、`words` 内容与顺序一致、`isLiked` 正确。
- 旧库中某 `bookId` 只在 `wordsList` 存在时生成“未关联单词_*”节点且不丢词。
- 第二次调用 `migrateIfNeeded` 返回 `None`，数据不翻倍。
- 制造校验失败（如插入重复/非法数据或 mock verify 抛错），断言原旧库文件被还原、新库被清理、未标记完成。
- WAL 场景：旧库数据在 `-wal` 中未 checkpoint 时迁移仍能读到。

---

## 阶段 B：数据层与架构升级

### B1 “文件系统”模型命名、约束与操作补齐（P2）

**现状**

- [Word.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/model/Word.kt#L9-L24) 中 `Book` 同时表示目录与单词本（`isFile`），所有类仍叫 Book/BookActivity/BookViewModel/BookAdapter，语义混乱。
- [BooksDao.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/dao/BooksDao.kt#L11-L26) 没有同目录重名校验、没有按名称排序、没有节点统计、没有移动操作；`Book.parentId`、`isFile` 为 `val`，创建后不可改。
- 目录列表没有词数/子项数；删除目录直接级联删除子树，UI 无法提示影响范围。

**目标**

- Kotlin 模型改为文件系统语义（`Node` + `NodeType`），物理表名可先保持 `books`/`words` 以减少迁移风险；如要改表名为 `nodes` 需单独 schema 版本与迁移测试。
- 增加名称规范约束、节点统计查询、移动/路径查询、删除影响范围统计。

**具体改动**

1. `logic/model/Word.kt` 重命名/拆分（文件名可改为 `Node.kt`，保留 `Word.kt` 中的 `Word`/`Tip`）：

```kotlin
enum class NodeType { DIRECTORY, FILE }

@Entity(
    tableName = "books", // 物理表名暂保留，避免高成本跨外键重建
    indices = [
        Index("parentId"),
        Index(value = ["parentId", "name"], unique = true) // 见下方迁移说明
    ],
    foreignKeys = [ForeignKey(Node::class, ["id"], ["parentId"], onDelete = CASCADE)]
)
data class Node(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val parentId: Long,
    var name: String,
    val isFile: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val type: NodeType get() = if (isFile) NodeType.FILE else NodeType.DIRECTORY
}
```

- 全局将 `Book` 引用替换为 `Node`：涉及 [BooksDao.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/dao/BooksDao.kt)、[Repository.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/Repository.kt)、[BookViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookViewModel.kt)、[BookAdapter.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookAdapter.kt)、[BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt)、[BookDialogActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookDialogActivity.kt)、[MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt)、测试类 `BooksDaoTest`/`BookTest`/`WordsDaoTest`。
- 类文件是否重命名为 `DirectoryActivity` 等可按团队偏好；建议至少把 `Book` 模型改名为 `Node`，`BookViewModel` 可重命名为 `DirectoryViewModel`，降低后续阅读成本。

2. 增加 `NodeSummary` 与统计/操作 DAO（`logic/dao/BooksDao.kt` 可改名 `NodeDao.kt`）：

```kotlin
data class NodeSummary(
    val id: Long,
    val parentId: Long,
    val name: String,
    val isFile: Boolean,
    val wordCount: Int,
    val childCount: Int
)

data class DeleteStats(val nodeCount: Int, val wordCount: Int)

data class NodePathItem(val id: Long, val name: String, val isFile: Boolean)

@Dao
interface NodeDao {
    @Insert suspend fun insertNode(node: Node): Long
    @Query("update books set name = :name, updatedAt = :updatedAt where id = :id and id != 0")
    suspend fun renameNode(id: Long, name: String, updatedAt: Long)
    @Query("update books set parentId = :newParentId, updatedAt = :updatedAt where id = :id and id != 0")
    suspend fun moveNode(id: Long, newParentId: Long, updatedAt: Long)
    @Query("delete from books where id = :id and id != 0")
    suspend fun deleteNode(id: Long)
    @Query("select exists(select 1 from books where id = :id)")
    suspend fun nodeExists(id: Long): Boolean
    @Query("select * from books where id = :id")
    suspend fun getNode(id: Long): Node?
    @Query("select id from books where parentId = :parentId and name = :name collate nocase and id != 0")
    suspend fun findChildByName(parentId: Long, name: String): Long?

    @Query("""
        select b.id as id, b.parentId as parentId, b.name as name, b.isFile as isFile,
          (select count(*) from words w where w.ownerId = b.id) as wordCount,
          (select count(*) from books c where c.parentId = b.id and c.id != 0) as childCount
        from books b
        where b.parentId = :parentId and b.id != 0
        order by b.id
    """)
    suspend fun getChildren(parentId: Long): List<NodeSummary>

    @Query("""
        with recursive subtree(id) as (
            select :nodeId
            union all
            select b.id from books b join subtree s on b.parentId = s.id
            where b.id != 0
        )
        select
          (select count(*) from subtree) as nodeCount,
          (select count(*) from words where ownerId in (select id from subtree)) as wordCount
    """)
    suspend fun getDeleteStats(nodeId: Long): DeleteStats

    @Query("""
        with recursive ancestors(id, parentId, name, isFile, depth) as (
            select id, parentId, name, isFile, 0 from books where id = :nodeId
            union all
            select b.id, b.parentId, b.name, b.isFile, a.depth + 1
            from books b join ancestors a on b.id = a.parentId
            where a.id != 0 and b.id != 0
        )
        select id as id, name as name, isFile as isFile from ancestors order by depth desc
    """)
    suspend fun getPath(nodeId: Long): List<NodePathItem>
}
```

说明：
- `getDeleteStats` 的递归在根节点 `parentId=0` 自引用时用 `where b.id != 0` 防止死循环；统计 `nodeCount` 包含被删除节点自身，UI 展示时用 `nodeCount - 1` 表示子项数。
- `getPath` 从当前节点向上直到根，返回顺序为根→当前节点（`depth desc`）；注意 SQL 返回列需与 `Book` 字段匹配，建议定义独立 `NodePathItem(id, name, isFile)` 投影。
- 移动目录前在 Repository 事务内校验：`id != 0`、目标存在且 `!isFile`、目标不在自己的子树内（可复用 `subtree` SQL 查询或 `getPath(newParentId)` 中不含 `id`）、目标目录下无同名项。

3. Repository 增加原子方法（统一在 `db.withTransaction` 内完成校验与写入）：

```kotlin
sealed interface NodeOpResult {
    data class Success(val value: Any? = null) : NodeOpResult
    data class Error(val message: String) : NodeOpResult
}

suspend fun createNode(parentId: Long, rawName: String, isFile: Boolean): Result<Long> {
    val name = rawName.trim()
    return runCatching {
        db.withTransaction {
            if (name.isEmpty()) throw IllegalArgumentException("名称不能为空")
            if (booksDao.findChildByName(parentId, name) != null) {
                throw IllegalArgumentException("当前目录已存在同名项目")
            }
            booksDao.insertNode(Node(0, parentId, name, isFile))
        }
    }
}

suspend fun renameNode(id: Long, rawName: String): Result<Unit> {
    val name = rawName.trim()
    return runCatching {
        db.withTransaction {
            if (id == 0L) throw IllegalArgumentException("根目录不能重命名")
            if (name.isEmpty()) throw IllegalArgumentException("名称不能为空")
            val node = booksDao.getNode(id) ?: throw IllegalArgumentException("项目不存在")
            val duplicate = booksDao.findChildByName(node.parentId, name)
            if (duplicate != null && duplicate != id) throw IllegalArgumentException("当前目录已存在同名项目")
            booksDao.renameNode(id, name, System.currentTimeMillis())
        }
    }
}
```

（`deleteNode`、`moveNode` 同理；`getDeleteStats` 直接透传。）

4. 唯一索引的 schema 迁移：`books(parentId, name)` 在存量数据中可能存在重名（旧数据允许重名）。若直接建唯一索引会迁移失败，建议：
   - 在阶段 A 先通过应用层 `findChildByName` 校验阻止新增重名；
   - 下一版本迁移中，在 `Migration.migrate` 内先查询重名组，对非保留项追加 ` (id)` 后缀（如 Kotlin 遍历 `SELECT parentId, name, COUNT(*) ... HAVING COUNT(*) > 1` 后逐个 `UPDATE books SET name = ? WHERE id = ?`），再 `CREATE UNIQUE INDEX index_books_parentId_name ON books(parentId, name)`；
   - 如不想处理存量，可暂不加唯一索引，仅保留应用层校验，并在文档/测试中说明。

**测试**

- `NodeDao` 测试：重名创建返回 `Error("当前目录已存在同名项目")`；改名重名校验；移动目录到自身子树被拒；删除影响统计正确（子目录 + 单词数）；`getPath(leaf)` 返回完整路径。
- `BooksDaoTest` 全部改为 `Node` 后回归通过。

---

### B2 Flow 单一数据源与 ViewModel/UI 状态收敛（P2）

**现状**

- DAO 全是 `suspend` 查询，ViewModel 手工维护 `MutableList` + `MutableLiveData` + `postValue`，列表刷新靠手工调用；搜索/收藏在 Adapter 中过滤；数据双源导致 A1/A3 类问题。
- `Repository.getWords(ownerId, like)` 与 Adapter 的 `like` 过滤重复；搜索只能基于已加载内存列表。

**目标**

- Room `Flow` 作为唯一事实来源；ViewModel 只负责组合查询条件、映射 `UiState`、发送一次性事件。
- 写入只调用 Repository；成功后由 Flow 自动刷新 UI，不再手工改内存/刷新。

**具体改动**

1. `BooksDao`（或 `NodeDao`）新增 Flow 查询：

```kotlin
@Query("""
    select b.id as id, b.parentId as parentId, b.name as name, b.isFile as isFile,
      (select count(*) from words w where w.ownerId = b.id) as wordCount,
      (select count(*) from books c where c.parentId = b.id and c.id != 0) as childCount
    from books b
    where b.parentId = :parentId and b.id != 0
    order by b.name collate nocase
""")
fun observeChildren(parentId: Long): Flow<List<NodeSummary>>
```

2. `WordsDao` 新增带条件的 Flow 查询（收藏与关键词下推 SQL；关键词需转义 `%`/`_`）：

```kotlin
@Query("""
    select * from words
    where ownerId = :ownerId
      and (:onlyLiked = 0 or isLiked = 1)
      and (:keyword = '' or word like '%' || :keyword || '%' escape '\'
           or translate like '%' || :keyword || '%' escape '\')
    order by id
""")
fun observeWords(ownerId: Long, onlyLiked: Boolean, keyword: String): Flow<List<Word>>
```

- ViewModel 侧将用户关键词中的 `\`、`%`、`_` 前加 `\` 转义后再传入；
- 如果暂不想做 SQL 转义，也可 `observeWords(ownerId): Flow<List<Word>>` 后由 ViewModel 用 `combine` 做内存过滤；单词量不大时同样可用，后续再优化。

3. `WordViewModel` 改为 `StateFlow` + `UiState`：

```kotlin
data class WordUiState(
    val loading: Boolean = true,
    val words: List<Word> = emptyList(),
    val keyword: String = "",
    val error: String? = null
)

class WordViewModel(
    private val repository: WordRepository,
    val bookId: Long,
    val bookName: String,
    val like: Boolean
) : ViewModel() {

    private val keyword = MutableStateFlow("")
    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<WordUiState> = keyword
        .debounce(250)
        .distinctUntilChanged()
        .flatMapLatest { kw ->
            repository.observeWords(
                ownerId = bookId,
                onlyLiked = like,
                keyword = escapeLike(kw.trim())
            ).map { words ->
                WordUiState(loading = false, words = words, keyword = kw)
            }
        }
        .catch { e -> emit(WordUiState(loading = false, error = e.message)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WordUiState())

    fun setKeyword(value: String) { keyword.value = value }

    private fun launchWrite(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: Exception) {
                _events.emit(UiEvent.Message("操作失败：${e.message ?: "未知错误"}"))
            }
        }
    }

    fun insertWord(word: String, translate: String, isLiked: Boolean) = launchWrite {
        repository.insertWord(Word(0, bookId, word, translate, isLiked))
    }
    fun updateWord(word: Word) = launchWrite { repository.updateWord(word) }
    fun deleteWord(id: Long) = launchWrite { repository.deleteWord(id) }
    fun setLike(id: Long, isLiked: Boolean) = launchWrite { repository.setLike(id, isLiked) }
    fun insertWords(list: List<Word>) = launchWrite { repository.insertWords(bookId, list) }
    fun replaceWords(list: List<Word>) = launchWrite { repository.replaceAll(bookId, list) }
    fun getAllWordsSnapshot(): List<Word> = uiState.value.words // 或在需要时 suspend 查询整本
}
```

- 注意：`getAllWordsSnapshot()` 用于批量导入原数据，若处于搜索过滤状态需改为 `runBlocking`/挂起查询 `repository.getWords(bookId, false)`，不能使用已过滤列表；建议 `WordActivity` 在打开 `ImportActivity` 前调用 ViewModel 的挂起方法或直接用当前 `uiState` 中的完整查询。
- `WordActivity` 观察 `uiState`（`repeatOnLifecycle` + `collect`）并提交给 `adapter.submitList(state.words)`；`searchEdit` 的 `doAfterTextChanged` 直接 `viewModel.setKeyword(...)`，不再需要“查询”按钮触发刷新（按钮可保留为收起键盘/立即触发）。
- 删除 `MutableLiveData`、`allWords`、`refresh()/refreshIO()`、`writeMutex` 等阶段 A 过渡代码。

4. `BookViewModel` 同样改为：

```kotlin
data class DirectoryUiState(
    val loading: Boolean = true,
    val nodes: List<NodeSummary> = emptyList(),
    val path: List<NodePathItem> = emptyList(),
    val keyword: String = ""
)

val uiState: StateFlow<DirectoryUiState> = repository.observeChildren(parentId)
    .combine(keyword) { list, kw -> ... } // 或 SQL/内存过滤
    .stateIn(...)
```

增删改全部调用 Repository 的 `Result` 方法，失败通过 `events` 发给 Activity 显示 Toast/Snackbar；成功后 Flow 自动推送新列表。

5. Repository 拆分（可选但推荐，便于测试）：
   - `logic/repository/NodeRepository.kt`：目录节点相关（observeChildren/getPath/create/rename/move/delete/stats）；
   - `logic/repository/WordRepository.kt`：单词相关（observeWords/getWords/insert/update/delete/setLike/insertAll/replaceAll/export/import）；
   - `MyApplication` 持有简单 `AppContainer`（`val nodeRepository by lazy`、`val wordRepository by lazy`），各 ViewModel 工厂通过 `(application as MyApplication).container` 获取，替代当前手工 `WordViewModelFactory` 只传 bookId/bookName/like 的写法。

**测试**

- 使用 `Room.inMemoryDatabaseBuilder` + `kotlinx-coroutines-test`：调用 ViewModel 写方法后，`uiState` 自动出现新单词；删除后自动消失。
- 关键词输入后 250ms 防抖生效（`advanceTimeBy`）；`like` 过滤与搜索组合正确；SQL 关键词含 `%` 时不会误匹配全部。
- 失败写操作不改变 `uiState`，并发出 `UiEvent.Message`。

---

### B3 状态恢复、导航与 Intent 契约（P2）

**现状**

- 页面参数以裸字符串在 6 个文件中传递：`"book_id"`、`"book_name"`、`"like"`、`"like_or_not"`、`"id"`、`"import_text"`、`"delete_all"`、`"is_file"`、`"book_name"` 等；历史 bug（新增词丢 `like`）正是 key 不一致导致。
- [MainViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainViewModel.kt#L13-L31) 未使用 `SavedStateHandle`；进程被杀后位置/模式/输入丢失。
- [BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt#L166-L174)：打开单词本时使用 `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TASK` 并 `finish()`，清空返回栈，返回键直接退出应用。
- 每层目录新建一个 `BookActivity` 实例，层级深时返回栈膨胀；没有路径导航。

**目标**

- 集中定义 Intent key（值保持不变以降低回归风险）；统一导航返回体验；可恢复的学习状态。
- 中期迁移到单 Activity + Navigation Component/Compose（可选），先完成类型安全契约与返回栈修复。

**具体改动**

1. 新增 `app/src/main/java/com/sunnyweather/wordmemory/ui/common/IntentKeys.kt`：

```kotlin
object IntentKeys {
    const val BOOK_ID = "book_id"
    const val BOOK_NAME = "book_name"
    const val LIKE = "like"
    const val WORD_ID = "id"
    const val WORD = "word"
    const val TRANSLATE = "translate"
    const val IMPORT_TEXT = "import_text"
    const val DELETE_ALL = "delete_all"
    const val IS_FILE = "is_file"
    const val TEXT_NOW = "text_now"
    const val CHINESE_FIRST = "chinese_first" // 新功能：替代 114514 魔法串，见 C6
}
```

替换所有裸字符串：`MainActivity`（L116、L125、L129、L398）、`BookActivity`（L41-L44、L103-L106、L112-L113、L161-L170、L180-L182）、`WordActivity`（L24-L26、L82-L85、L93-L95、L103-L104、L130-L131、L151、L181-L184）、`BookDialogActivity`（L21-L22、L38-L41）、`WordDialogActivity`（L22-L25、L36-L39）、`ImportActivity`（L59-L62）、`MainActivity` 抽屉导航（L188-L194）。key 字符串值保持不变（新增除外），保证同版本内页面跳转不破坏。

2. 修复返回栈（短期，最小改动）：
   - `BookActivity.openBook(book)`：移除 `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TASK` 与 `finish()`，直接 `startActivity(intent)`，这样从背诵页按返回键回到文件列表，而不是退出应用；
   - 若产品希望“打开单词本后清理中间目录页”，可用 `FLAG_ACTIVITY_CLEAR_TOP` 或后续 Navigation 的 `popUpTo`；先保证返回可用。

3. `MainViewModel` 状态恢复（阶段 A 后可用 `SavedStateHandle` 替代手工保存）：

```kotlin
class MainViewModel(
    private val repository: Repository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    var positionNow: Int
        get() = savedStateHandle[KEY_POSITION] ?: 0
        set(value) { savedStateHandle[KEY_POSITION] = value }

    var mode: Int
        get() = savedStateHandle[KEY_MODE] ?: 0
        set(value) { savedStateHandle[KEY_MODE] = value }

    // 输入与提示可选择保存到 savedStateHandle（数据量小）或仅保留在 ViewModel 中
    // 进程重建后至少保证 mode/position/已加载单词可恢复
}
```

ViewModel 工厂改为 `AbstractSavedStateViewModelFactory` 或 `SavedStateViewModelFactory`（配合 `CreationExtras`）创建；`Activity` 侧 `by viewModels { ... }`（引入 `activity-ktx`/`fragment-ktx` 后可用）。

4. 中期导航方案（二选一，推荐在不同迭代逐步迁移）：
   - **Navigation Component + 单 Activity**：路由 `directory/{nodeId}/{nodeName}/{liked}`、`words/{nodeId}/{nodeName}/{liked}`、`study/{nodeId}/{nodeName}/{liked}`、`favorites`；用 Safe Args 生成类型安全参数，`BookActivity`/`WordActivity`/`MainActivity` 改为 Fragment 或保留 Activity 仅做壳；
   - **Jetpack Compose 单 Activity**：`NavHost` 定义相同路由；文件列表、单词列表、学习页、对话框用 Compose 重写；可优先只迁移新页面（收藏、备份、设置），已有 Activity 页面保持不动，避免大爆炸式重写。

5. 路径与目录跳转：目录页新增 `NodePathItem` 列表后（见 C1），面包屑点击跳转可用 `startActivity(Intent(this, BookActivity::class.java).putExtra(...))` + `finish()` 逐级返回，或迁到 Navigation 后用 `popBackStack(route, inclusive = false)`。

**测试**

- Robolectric `ActivityScenario.recreate()`：`MainActivity` 旋转/重建后 `positionNow`、`mode`、当前单词、按钮可见性与输入内容保持；
- 进程重建模拟（`ActivityScenario` + 新 ViewModel）时通过 `SavedStateHandle` 恢复模式与位置；
- 从 `BookActivity` 打开 `MainActivity` 后按返回键回到 `BookActivity`（Robolectric 验证）。
- 所有页面跳转改用 `IntentKeys` 后，新增/编辑单词、收藏页新增不再丢失 `like` 字段（回归测试）。

---

### B4 schema 导出、Migration、备份恢复与撤销删除（P2）

**现状**

- [AppDatabase.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/logic/dao/AppDatabase.kt#L11)：`exportSchema = false`；[build.gradle.kts](file:///d:/Android%20Studio/projects/WordMemory/app/build.gradle.kts#L45-L72) 未配置 `room.schemaLocation`，后续升级无法编写/验证 Migration。
- 没有导出/备份/恢复功能，只能离线脚本迁库；删除目录/单词不可撤销。

**目标**

- 导出 schema，建立正式迁移测试；提供用户可操作的备份/恢复；可选软删除/撤销删除。

**具体改动**

1. `app/build.gradle.kts` 配置 schema 导出：

```kotlin
android {
    // ...
    defaultConfig {
        // ...
        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "$projectDir/schemas")
            }
        }
    }
}
// 或在 kapt 块中：
kapt {
    arguments {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}
```

`AppDatabase` 改为 `@Database(..., exportSchema = true)`；把生成的 `app/schemas/com.sunnyweather.wordmemory.logic.dao.AppDatabase/<version>.json` 纳入版本库。迁移注册统一放到 `AppDatabase.getDatabase()` 的 `.addMigrations(MIGRATION_3_4, MIGRATION_4_5, ...)`，禁止重新加回 `fallbackToDestructiveMigration`。

2. 迁移测试（`app/src/test/java/.../logic/dao/MigrationTest.kt`，Robolectric）：使用 Room 的 `MigrationTestHelper`（需要 `androidx.room:room-testing:2.7.2` 测试依赖）验证每个版本从旧 schema 数据迁移到新版本后表结构/数据/外键正确；至少覆盖：
   - 3→4 根节点 `parentId` 修正；
   - 4→5 新增字段/唯一索引（如有）；
   - 打开数据库后 `PRAGMA foreign_key_check` 为空。

3. 备份/恢复（新增 `logic/backup/BackupManager.kt` + `ui/backup` 入口）：
   - 数据格式（JSON，version 字段便于以后扩展）：

```json
{
  "version": 1,
  "exportedAt": 1730000000000,
  "roots": [
    {
      "name": "四级",
      "isFile": true,
      "children": [],
      "words": [
        { "word": "apple", "translate": "苹果", "isLiked": false }
      ]
    }
  ]
}
```

   - 目录项递归为 `children`，文件节点带 `words`；根目录本身不导出为节点（导入时挂到 `id=0` 根下）。
   - `BackupManager.export(context): String`：查询全表 `books` 与 `words`，按 `parentId` 建树，用 `org.json` 或 Gson 序列化（若用 Gson 需显式加入依赖，当前仅通过 `converter-gson` 间接引入且未使用，建议直接使用 Android 自带 `org.json` 或显式添加 `com.google.code.gson:gson`）。
   - `BackupManager.import(context, json, mode)`: 解析并校验 `version`（不支持版本报错）、字段非空；在 `db.withTransaction` 内执行：
     - `mode = REPLACE`：删除根下所有节点（`delete from books where id != 0` 级联删词），再按树递归插入新节点与单词；
     - `mode = MERGE`：逐层查找同名目录/文件（`findChildByName`），相同文件则追加不重复的单词或按选项覆盖；
     - 导入前弹出确认框说明将覆盖本地数据；失败回滚并提示。
   - UI 入口：在 `res/menu/nav_manu.xml` 增加“导出备份 / 导入备份”，或新增“设置”页；使用 `ActivityResultContracts.CreateDocument("application/json")` 与 `OpenDocument()` 选择 SAF 文件；`lifecycleScope.launch` 中 IO 读写，完成后 Toast 提示导出/导入数量。这样也自然支持用户把备份放到外部存储，无需申请存储权限。
   - 头像图片可选：导出为 base64 放进 JSON 或单独 zip，MVP 可先只备份数据库。

4. 撤销删除（可选增强，推荐在 B1/B4 后做）：
   - **方案 1：软删除**。`books` 增加 `deletedAt: Long?`（`words` 不需要，随 owner 节点存活）；所有查询过滤 `deletedAt IS NULL`；删除目录时在同一事务内用递归 CTE 把整个子树设为 `deletedAt = now`；提供“最近删除”页面展示被删顶层节点，恢复即清空该子树 `deletedAt`，彻底删除再物理删除；后台清理超过 7 天的数据。
   - **方案 2：操作快照撤销**。删除前把子树节点与单词序列化为内存 DTO，Snackbar 的“撤销”回调在事务中重新创建目录与单词（id 会变化，需重新映射父子/owner 关系）。实现简单但仅支持本次删除操作、进程死亡失效；若时间有限可先做方案 2。
   - 当前 [BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt#L146-L156) 与 [WordActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordActivity.kt#L162-L172) 的删除确认框应至少先显示影响数量（见 C1/C2）。

---

## 阶段 C：前端与交互改造

### C1 文件管理器：面包屑、图标、词数、排序、空状态、删除影响提示（P3）

**现状**

- [activity_book.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/layout/activity_book.xml) 只有 Toolbar + 搜索框 + RecyclerView；没有路径、空状态、排序。
- [book_item.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/layout/book_item.xml)：只有名称与 3 个 30dp 按钮（打开/删除/改名），无图标、无词数/子项数提示；目录和文件外观无区分。
- [BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt#L146-L156) 删除确认框固定文案“删除这个文件？”，不区分目录/文件，不提示级联删除范围；删除根目录未保护。
- [BookAdapter.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookAdapter.kt#L37-L58) 无空状态与 subtitle；数据为原始 `Book` 列表。

**目标**

- 文件列表呈现“目录/文件”语义，提供路径导航、统计信息、排序与安全的删除确认。

**具体改动**

1. `res/layout/activity_book.xml`：
   - Toolbar 下方新增面包屑容器：

```xml
<HorizontalScrollView
    android:id="@+id/breadcrumbScroll"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:fillViewport="true"
    android:scrollbars="none">
    <LinearLayout
        android:id="@+id/breadcrumbBar"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:orientation="horizontal"
        android:paddingHorizontal="10dp"
        android:paddingVertical="4dp"/>
</HorizontalScrollView>
```

   - 搜索行保留 `searchEdit`、`search` 两个 ID（兼容现有测试/逻辑），但 `searchEdit` 增加 `android:imeOptions="actionSearch"`、`android:singleLine="true"`、`android:hint="@string/search_nodes"`；
   - RecyclerView 下方或 FrameLayout 包裹新增空状态视图：

```xml
<LinearLayout
    android:id="@+id/emptyView"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center"
    android:orientation="vertical"
    android:visibility="gone">
    <TextView android:id="@+id/emptyText" ... android:text="@string/empty_directory"/>
    <Button android:id="@+id/emptyAction" ... android:text="@string/create_first_node"/>
</LinearLayout>
```

   - 将 `addBook` 文本按钮改为 `MaterialButton` icon-only 或放在 Toolbar `menu` 中（`android:id` 可保持 `addBook` 以免影响代码）；增加排序按钮 `sortBtn`（或菜单项）。

2. `res/layout/book_item.xml`：
   - 左侧新增图标 `ImageView id=nodeIcon`（`@drawable/ic_folder` / `@drawable/ic_file`，需新增 vector drawable）；
   - 名称下方新增 `TextView id=nodeSubtitle`，`textSize="14sp"`，颜色使用 `@color/textSecondary`；
   - 将三个 `Button` 改为 `ImageButton` 或 `MaterialButton`（`style="@style/Widget.MaterialComponents.Button.TextButton"`），`layout_width/height="48dp"`，增加 `android:contentDescription`（打开/删除/重命名），图标使用 `app:icon` 或 `android:src`；`open` 按钮在目录项 `GONE` 时释放布局（用 `ConstraintLayout` 或保持 LinearLayout）。
   - 长按整行可作为重命名/删除菜单入口（可选，与按钮并存）。

3. `BookAdapter` 改为 `NodeSummary`：

```kotlin
class BookAdapter(
    private val onDeleteClick: (NodeSummary) -> Unit,
    private val onRenameClick: (NodeSummary) -> Unit,
    private val onOpenClick: (NodeSummary) -> Unit,
    private val onItemClick: (NodeSummary) -> Unit,
) : RecyclerView.Adapter<BookAdapter.ViewHolder>() {

    private var nodes: List<NodeSummary> = emptyList()

    fun submitList(list: List<NodeSummary>) {
        nodes = list
        notifyDataSetChanged() // 后续可换 ListAdapter + DiffUtil
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val node = nodes[position]
        holder.apply {
            bookName.text = node.name
            nodeIcon.setImageResource(if (node.isFile) R.drawable.ic_file else R.drawable.ic_folder)
            nodeSubtitle.text = if (node.isFile) "${node.wordCount} 个单词"
                             else "${node.childCount} 个项目"
            open.visibility = if (node.isFile) View.VISIBLE else View.GONE
            open.setOnClickListener { onOpenClick(node) }
            bookDeleteBtn.setOnClickListener { onDeleteClick(node) }
            bookSetBtn.setOnClickListener { onRenameClick(node) }
            itemView.setOnClickListener { onItemClick(node) }
        }
    }
}
```

4. `BookViewModel` 增加路径与删除统计（阶段 B Flow 设计下）：

```kotlin
fun observePath(): Flow<List<NodePathItem>> = repository.observePath(parentId)
fun getDeleteStats(nodeId: Long): DeleteStats = repository.getDeleteStats(nodeId)
```

`BookActivity` 观察后动态生成面包屑：每个节点一个可点击 `TextView`，之间加 `TextView("/")`；点击祖先节点可通过 `startActivity(BookActivity 对应 bookId)` 或后续 Navigation `popBackStack` 跳转；根节点点击可用 `finish()` 或直接启动根目录。把 `emptyView` 与列表联动：`emptyView.visibility = if (nodes.isEmpty()) VISIBLE else GONE`；`emptyText` 根据搜索词区分“没有匹配项”与“当前目录为空”。`emptyAction` 点击打开新建对话框。

5. 删除确认（`BookActivity.deleteBook(node)`）：

```kotlin
fun deleteBook(node: NodeSummary) {
    if (node.id == MyApplication.ROOT) return // 根目录不可删
    lifecycleScope.launch {
        val stats = viewModel.getDeleteStats(node.id)
        val type = if (node.isFile) "单词本" else "目录"
        val childInfo = if (node.isFile) "包含 ${stats.wordCount} 个单词"
                        else "包含 ${stats.nodeCount - 1} 个子项、${stats.wordCount} 个单词"
        AlertDialog.Builder(this)
            .setTitle("删除$type「${node.name}」？")
            .setMessage("$childInfo，删除后不可恢复${if (node.isFile) "" else "（子目录中的单词也会一并删除）"}。")
            .setPositiveButton("删除") { _, _ -> viewModel.deleteBookItem(node.id) }
            .setNegativeButton("取消", null)
            .show()
    }
}
```

`WordActivity.onDeleteClick` 文案改为“删除单词「xxx」？”（可传 `Word` 对象进回调），并同样在删除后提供 Snackbar 撤销（取决于 B4 是否实现软删除/快照）。

6. 排序：在 `BookViewModel` 维护 `sortOrder: StateFlow<SortOrder>`（`NAME_ASC / NAME_DESC / ID_ASC`），Flow 中对列表排序（或 DAO 提供固定查询）；Toolbar 增加排序菜单项循环切换，排序状态可用 `SavedStateHandle` 保存。

7. 搜索：将 `BookViewModel.searchMessage` 改为 `MutableStateFlow<String>`，用 `debounce(250)` 过滤节点；`BookAdapter` 不再接收 `searchMessage`；空关键词显示全部。

**测试**

- Robolectric：根目录为空时显示 `emptyView`，新增节点后隐藏；目录项显示子项数、文件显示词数；点击删除先弹影响统计；删除根目录被阻止；面包屑点击后打开对应层级；搜索防抖后列表正确过滤且原列表不受影响。

---

### C2 新建/编辑对话框校验与交互（P3）

**现状**

- [BookDialogActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookDialogActivity.kt#L27-L45)：无论新建还是编辑都显示 `radioGroup`（目录/单词表），编辑时返回的 `is_file` 在 `BookActivity` 被忽略（[BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt#L101-L117) 的 `setResultLauncher` 只读 `book_name`/`book_id`），用户可改类型但无效；空名称直接 `finish`，无提示；`activity_book_dialog.xml` 的 `EditText` 高 150dp 适合多行，不适合名称。
- [WordDialogActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordDialogActivity.kt#L32-L42)：允许空单词/空翻译；无重复词校验；`activity_word_dialog.xml` 两个 150dp 输入框缺少标签关联与错误展示。
- [BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt#L110-L117) 对空名称静默忽略；[WordActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordActivity.kt#L92-L100) 无校验。

**具体改动**

1. 布局：
   - `activity_book_dialog.xml`：使用 `TextInputLayout` 包裹 `bookEdit`（保留 `bookEdit` ID），设置 `android:inputType="text"`、`android:maxLines="1"`、`android:layout_height="wrap_content"`、`android:imeOptions="actionDone"`；`radioGroup` 增加 `android:id` 已在；增加 `TextView id=errorText`（可选，或使用 `TextInputLayout.error`）；高度从 150dp 改为 wrap_content，外层加 `ScrollView` 防止小屏/键盘遮挡。
   - `activity_word_dialog.xml`：`wordEdit`、`translateEdit` 分别包进 `TextInputLayout`（设置 `hint="@string/word"` / `@string/translate`，可选 `app:endIconMode="clear_text"`），`layout_height="wrap_content"` + `minLines`/`maxLines` 合理；增加 `ScrollView` 与底部按钮固定；保留现有 ID 以兼容测试。
2. `BookDialogActivity`：
   - 读取 `book_id` 判断编辑模式：`val isEdit = bookId != MyApplication.BOOK_NOT_ENOUGH`；编辑时 `radioGroup.visibility = View.GONE`（或禁用）；
   - 点击完成时校验：`bookName.isBlank()` → 设置 `bookEdit.error = "名称不能为空"` 并 `return`（不 finish）；若传入同层已有名称列表（`IntentKeys.SIBLING_NAMES`）且编辑未改名/新建重名 → `bookEdit.error = "当前目录已存在同名项目"`；不通过 `setResult` 关闭；
   - `BookActivity` 打开新建/编辑对话框时把当前显示列表的名称通过 `ArrayList<String>` extra 传入（搜索状态下也应传全量列表，可由 ViewModel 提供）；
   - 编辑时仍只回传 `book_name`、`book_id`；新建回传 `book_name`、`is_file`。
3. `WordDialogActivity`：
   - 点击完成校验 `word.isBlank()` / `translate.isBlank()`，分别设置 `wordEdit.error`、`translateEdit.error`，不关闭；
   - 传入 `IntentKeys.SIBLING_WORDS`（同文件已有单词列表）或由 ViewModel 回调校验重复词（可按需）；新增时 `like` 由调用方传入的 `IntentKeys.LIKE` 决定（[WordActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordActivity.kt#L129-L133) 已传入 `like`，但新增回调读取 `data.getBooleanExtra("like", false)`，统一用 `IntentKeys.LIKE` 即可修复历史 key 不一致）；
   - `WordActivity` 新增/编辑回调统一使用 `IntentKeys.LIKE`（当前代码 L92-L95 已使用 `"like"`，替换为常量即可）。
4. 输入法体验：在对话框 `EditText` 设置 `imeOptions="actionNext"` / `"actionDone"` 并监听 `setOnEditorActionListener` 将焦点移到下一项或触发“完成”按钮。

**测试**

- `BookDialogActivity` 空名称、重名不关闭且显示错误；编辑模式下 `radioGroup` 不可见且不会回传 `is_file`；正常新建/编辑返回正确 extras。
- `WordDialogActivity` 空单词/空翻译不关闭；正常保存回传 `word`/`translate`/`like`/`id`。

---

### C3 搜索实时化、空状态与匹配高亮（P3）

**现状**

- [activity_book.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/layout/activity_book.xml#L51-L73)、[activity_word.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/layout/activity_word.xml#L63-L85)：搜索需要点击“查询”按钮；`searchEdit` 无清除按钮、无 `imeOptions`。
- 搜索过滤在 Adapter（见 A1），且无“无匹配结果”提示，无匹配高亮。

**具体改动**

1. 布局：两个页面的搜索框改为 `TextInputLayout` 包裹（保留 `searchEdit` ID）并设置：
   - `android:imeOptions="actionSearch"`、`android:singleLine="true"`；
   - `app:endIconMode="clear_text"` 或在 `searchEdit` 上设置 `drawableEnd`（需要自定义清除点击）；`hint="@string/search_words"` / `@string/search_nodes`；
   - 搜索行与 RecyclerView 外包 `FrameLayout`，加入 `emptyView`（同 C1），当搜索无结果时显示“没有找到匹配的单词/目录”。
2. 逻辑：
   - 删除“查询”按钮依赖（保留 `Button` 作为键盘搜索/无障碍入口或直接移除 `id=search` 但需同步更新测试）；在 `searchEdit.doAfterTextChanged` 中调用 `viewModel.setKeyword(text)`，由阶段 B 的 `debounce(250)` 驱动查询；键盘 `actionSearch` 立即触发当前关键词查询/收起键盘；
   - 单词页搜索逻辑统一在 ViewModel/SQL，`WordAdapter` 只展示结果；
   - 大小写不敏感已由 `ignoreCase`/SQLite `LIKE` 处理（SQLite LIKE 对 ASCII 默认不区分大小写，中文不受影响；如需中文/Unicode 大小写一致性，可在 ViewModel 内存过滤或自定义 `COLLATE NOCASE` 注意范围）；
   - 匹配高亮（可选）：`WordAdapter` 接收当前关键词，在 `onBindViewHolder` 中使用 `SpannableString` + `ForegroundColorSpan` 高亮 `wordText`/`translateText` 中的关键词片段。
3. 空状态联动：`uiState.words.isEmpty()` 时显示 `emptyView`，搜索词非空提示“没有找到匹配的单词”，否则提示“这个单词本还没有单词”。

**测试**

- 输入关键词 250ms 后列表更新且源数据不变；清空关键词恢复完整列表；无结果显示空状态；点击清除按钮清空搜索框与结果。

---

### C4 背诵/默写页：状态驱动、模式控件与手势/歌词式布局（P3）

**现状**

- [activity_main.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/layout/activity_main.xml#L44-L90)：`viewSwitcher` 固定 180dp、`translate` 固定 110dp、`wordTips` 固定 90dp，长释义会被裁剪；[MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L222-L319) 每次 `setMainText()` 都 `findViewById` 十多个控件并重复注册监听器；模式切换靠菜单项 `memoryOrNot`/`randomOrNot`（L405-L457）。
- 固定高度也没有横屏资源（`layout-land`），边到边用 `status_bar_height - 20` hack（L110-L114）。

**具体改动**

1. 布局重构为 `ConstraintLayout`（或保留 RelativeLayout 但改尺寸）：
   - 顶部 Toolbar 下方增加模式 Chip 组：`ChipGroup` 包含 `Chip id=modeMemoryChip`（背诵/默写切换）、`Chip id=modeRandomChip`（顺序/随机）、`Chip id=modeLikeChip`（仅在收藏模式显示/禁用），或保留菜单并通过图标 + 标题提示；
   - `translate` 去掉固定 `110dp` 高度，改为 `wrap_content` 并放入 `ScrollView`/设置 `maxHeight` 与滚动；`viewSwitcher` 高度改为 `0dp` + `layout_constraintHeight_percent="0.35"` 或 `wrap_content` + `minHeight`；
   - 单词位置行可改为 `MaterialProgressBar` 或保留 `第 x / y` 文本，新增进度条 `LinearProgressIndicator id=progressBar`；
   - `wordEdit` 增加 `android:imeOptions="actionDone"`、`android:inputType="textVisiblePassword"`（避免自动纠错干扰默写）或自定义 `inputType="text"`；
   - 根布局设置 `android:fitsSystemWindows="true"` 或使用 `ViewCompat.setOnApplyWindowInsetsListener` 处理 insets，删除 `topMargin`/`bottomMargin` hack 与 `status_bar_height - 20`；
   - 新增 `res/layout-land/activity_main.xml` 或让布局自适应横屏（可滚动、左右分栏）。
2. `MainActivity` 逻辑：
   - 按 A5 重构为 `bindViews()` + `setupEvents()` + `renderMainUi()`；使用 ViewBinding（见 D1）后删除所有 `findViewById` 与字段重复命名（当前字段 `wordEdit` 与局部变量 `wordEdit` 重名）；
   - 模式 Chip 点击调用对应的 `viewModel.mode = viewModel.mode xor MODE_MEMORY/MODE_RANDOM`，先 `saveInputAndTips()`，再 `clearChangeable()`、`invalidateOptionsMenu()`、`reSetWordsShow(...)`；同步更新 Chip 选中态；保留菜单项兼容或移除菜单；
   - 为根视图/单词区域增加左右滑动切换：`GestureDetector.SimpleOnGestureListener` 在 `onFling` 中判断水平位移阈值后调用 `moveTo(position ± 1)`（需处理与 `wordEdit` 输入/滚动的冲突，优先在非编辑态或 ViewSwitcher 上生效）；
   - `wordEdit` 设置 `setOnEditorActionListener`：`IME_ACTION_DONE` 时调用 `finish` 判题并尝试下一个单词；
   - 列表为空时显示空状态/引导进入单词本，而不是仅设置 `translate.text`。
3. 无障碍：所有触控目标至少 48dp；为图标按钮补充 `contentDescription`；文本对比度按 Material 主题调整。

**测试**

- Robolectric：旋转/重建后 UI 状态完整（与 A5 共用）；
- `moveTo` 前输入被保存、提示颜色/文本保留；
- Chip 切换模式后 `mode` 位与展示列表正确；横屏资源配置可加载（Robolectric qualifiers `land`）。

---

### C5 “我的收藏”产品语义调整（P3）

**现状**

- [BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt) 与 [BookViewModel.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookViewModel.kt) 在 `like=true` 时仍调用 `getBooksFromDir(parentId)` 展示整棵目录树，没有收藏词的文件也会出现；进入目录后子项也不做收藏过滤；收藏页仍允许删除整本书/新建目录（虽然添加按钮被替换为 Toast，但删除/改名仍生效）。
- [MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L187-L197) 抽屉“我的收藏”只是把 `like=true` 传给 `BookActivity`。

**目标**

- “我的收藏”应直接呈现收藏单词，而不是复用文件树；或至少只展示包含收藏词的单词本并标注数量。

**具体改动（推荐方案：独立收藏列表）**

1. 新增 `Word` 跨文件查询（`WordsDao`）：

```kotlin
data class FavoriteWord(
    val id: Long,
    val ownerId: Long,
    val word: String,
    val translate: String,
    val isLiked: Boolean,
    val nodeName: String
)

@Query("""
    select w.id as id, w.ownerId as ownerId, w.word as word,
           w.translate as translate, w.isLiked as isLiked,
           b.name as nodeName
    from words w join books b on w.ownerId = b.id
    where w.isLiked = 1
    order by w.id
""")
fun observeFavorites(): Flow<List<FavoriteWord>>
```

2. 新增 `FavoritesActivity` + `FavoritesViewModel` + `FavoritesAdapter`（或复用 `WordAdapter` 扩展节点名列）：
   - 布局 `activity_favorites.xml`：Toolbar（标题“我的收藏”）、RecyclerView、空状态“还没有收藏单词”；
   - 条目显示单词、翻译、来源单词本名称（`nodeName`），支持取消收藏（`wordRepository.setLike(id, false)`，Flow 自动移除）、点击跳转到所属单词本学习页（携带 `IntentKeys.BOOK_ID=ownerId`、`IntentKeys.LIKE=true`）；
   - 抽屉菜单 `R.id.like` 改为启动 `FavoritesActivity`，不再传 `like=true` 给 `BookActivity`；
   - `BookActivity`/`BookViewModel` 删除 `like` 相关分支与“收藏模式禁止添加”的 toast 逻辑，目录页只做文件浏览。
3. 过渡方案（若暂不新增页面）：`BookViewModel` 在 `like=true` 时查询 `select ... from books b where exists (select 1 from words w where w.ownerId=b.id and w.isLiked=1)`，列表 item 显示收藏数；隐藏添加/删除/改名操作；进入单词本后按收藏过滤（当前 `WordViewModel(like=true)` 已实现）。此方案仍需保留 `like` 透传，但避免展示无效文件。

**测试**

- 收藏列表只显示 `isLiked=1` 的单词并带来源文件；取消收藏后条目消失；点击条目打开对应单词本收藏模式；收藏页不可删除目录/文件。

---

### C6 批量导入交互与格式协议去魔法化（P3）

**现状**

- [WordActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordActivity.kt#L109-L124) 用魔法字符串 `"114514"` 判断“中文在前/单词在前”；[activity_import.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/layout/activity_import.xml#L67-L70) 提示文案写死在布局中。
- [ImportActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/ImportActivity.kt#L30) 变量 `export` 实际执行“带入现有数据以批量修改”，命名与行为相反；格式校验只数 `\n` 奇偶，空行/空词未处理；覆盖全部单词前仅在点击“批量修改”弹窗，点“完成”时无最终数量确认。
- [ImportActivityTest.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/test/java/com/sunnyweather/wordmemory/ui/person/ImportActivityTest.kt) 依赖 `R.id.export`、`R.id.finish`、`import_text`、`delete_all` 等，改造需同步更新测试。

**目标**

- 用显式选项替代魔法前缀；按钮命名准确；导入前显示解析结果与覆盖影响；格式校验准确。

**具体改动**

1. `activity_import.xml`：
   - 增加 `RadioGroup id=orderGroup` 两个 `RadioButton`：`orderWordFirst`（默认，单词在前）、`orderChineseFirst`（中文在前）；
   - 将 `export` 按钮 `android:id="@+id/useCurrent"`，文案改为“使用当前内容”，仍保留原 ID `export` 也可以（避免测试大改，但推荐改名并更新测试）；`finish` 文案改为“开始导入”；
   - 将 `hint` 中的长文本移到 `res/values/strings.xml`（如 `import_hint`），说明去掉 `114514` 规则。
2. `ImportActivity.kt`：
   - 点击完成时：
     - 规范化换行与冒号逻辑保留（目前把 `:：∶﹕` 替换为 `\n`，需注意单词本身含冒号的情况较少，可保留并说明）；
     - 校验：去掉尾部空行后不能为空；总行数必须为偶数（当前用换行计数奇偶等价，但建议 `lines.filter { it.isNotBlank() }.let { it.size % 2 == 0 && it.isNotEmpty() }`）；对每组两行 trim 后检查非空；格式错误时 Toast/内联错误并指出大致行号；
     - 回传 `import_text`、`delete_all`、以及 `chinese_first = orderGroup.checkedRadioButtonId == R.id.orderChineseFirst`；
     - 若 `deleteAll == true`，在 `finish` 前弹出最终确认：由调用方 `WordActivity` 计算还是 Import 直接显示“将替换本单词本所有单词”？ImportActivity 不知道现有词数，可通过 Intent 传入 `existing_count`（WordActivity 构造 intent 时传入 `viewModel.getAllWords().size`），弹窗“将用解析出的 N 个单词替换现有 M 个单词，是否继续？”。
   - 点击“使用当前内容”后隐藏按钮并设 `deleteAll = true`；可在标题或说明中显示“批量修改模式”。
3. `WordActivity.kt` 解析逻辑：
   - 删除 `input.substring(0..5) == "114514"` 分支；读取 `val chineseFirst = data.getBooleanExtra(IntentKeys.CHINESE_FIRST, false)`；
   - 构造 `Word` 时 `isLiked = viewModel.like`（当前收藏模式已隐藏批量导入，可统一为 `false` 或按当前模式）；
   - 解析后先 `wordsList = rawList.filter { it.word.isNotBlank() && it.translate.isNotBlank() }` 或直接拒绝空行并提示；
   - 调用 A2 的事务化 `viewModel.replaceWords/insertWordsList`。
4. `ImportActivityTest` 更新：增加 `chinese_first` 断言、空行/空词校验用例、最终确认弹窗交互（Robolectric `ShadowAlertDialog`）。

**测试**

- 中文在前/单词在前两种输入都能正确解析；不再支持 `114514` 前缀（或兼容一个版本并在 UI 提示弃用）；
- 空输入、奇数行、空单词/空翻译均不关闭页面并提示；
- 批量修改确认后返回 `delete_all=true`；普通导入返回 `false`；解析数量正确。

---

### C7 主题、深色模式、边到边与无障碍/文案资源化（P3）

**现状**

- [themes.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/values/themes.xml#L3-L10) 继承 `Theme.MaterialComponents.DayNight.NoActionBar`，只设置了 `actionMenuTextColor`；[colors.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/values/colors.xml) 仅有浅色硬编码；[values-night/colors.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/values-night/colors.xml) 存在但需核对主色；所有页面手写 `status_bar_height - 20`、`navigation_bar_height` 设置 `topMargin`/`bottomMargin`（[MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L110-L114)、[BookActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/BookActivity.kt#L90-L99)、[WordActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/WordActivity.kt#L56-L65)、[ImportActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/person/ImportActivity.kt#L39-L48)）。
- [strings.xml](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/res/values/strings.xml) 只有 `app_name`，其余文案硬编码在布局/Kotlin；图标按钮无 `contentDescription`；`book_item`/`word_item` 按钮仅 30dp。
- [MainActivity.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/ui/home/MainActivity.kt#L459-L466) 重写已废弃的 `onBackPressed()`；[MyApplication.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/MyApplication.kt#L17-L25) 的 Toast 限流固定数组 `MutableList(10)`，tag ≥ 10 会越界；[AdvanceMethod.kt](file:///d:/Android%20Studio/projects/WordMemory/app/src/main/java/com/sunnyweather/wordmemory/AdvanceMethod.kt#L14-L24) 参数顺序易用错。

**具体改动**

1. 主题与颜色：
   - 升级为 `Theme.Material3.DayNight.NoActionBar`（`material:1.12.0` 支持 Material3），定义 `colorPrimary/colorOnPrimary/colorSurface/colorOnSurface/colorError` 等语义颜色；
   - `values/colors.xml` 与 `values-night/colors.xml` 分别定义浅/深色值；`Theme.WordMemory` 设置 `colorPrimary`、`android:statusBarColor`（或配合 edge-to-edge 透明状态栏）、`actionMenuTextColor` 等；
   - 修复 `editColor`、`background`、`colorButtonText` 在深色下的对比度，统一使用 `?attr/colorSurface` 等语义属性。
2. 边到边：
   - 保留 `enableEdgeToEdge()`，删除布局中 `topMargin`/`bottomMargin` 魔法高度与所有 `status_bar_height - 20` 代码；在每个页面根布局使用：

```kotlin
ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
    val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
    view.updatePadding(top = bars.top, bottom = bars.bottom)
    insets
}
```

   或布局中 `android:fitsSystemWindows="true"` + `WindowInsetsCompat` 处理 IME（键盘遮挡输入框时）。
3. 触控与无障碍：
   - `book_item`、`word_item` 的行内按钮改为 48dp 触控区（图标视觉尺寸可保留 24-30dp，使用 `IconButton`/`MaterialButton` 40-48dp），添加 `android:contentDescription="@string/..."`；
   - 为图标、删除/收藏/打开/更多按钮补充 `contentDescription`；`EditText` 使用 `TextInputLayout` 提供关联 hint；支持 TalkBack 朗读有序；
   - 固定高度文本区域改为可滚动，字体缩放（200%）不截断：避免 `layout_height` 固定 dp，使用 `wrap_content`/约束百分比 + `ScrollView`；提供 `layout-land` 或响应式布局。
4. 文案与尺寸资源化：
   - `strings.xml` 增加全部硬编码文案（按钮、Toast、对话框标题/消息、搜索 hint、导入提示、模式名等），Kotlin 中使用 `getString(R.string.xxx)`/`context.getString`；
   - 抽 `dimens.xml` 常用间距/字号（当前已有 `dimens.xml`，检查并复用）；替换布局中硬编码 `10dp/20dp/30dp` 等（可逐步，不必一次全改）。
5. `onBackPressed` 迁移：`MainActivity` 使用 `onBackPressedDispatcher.addCallback(this) { if (drawerLayout.isDrawerOpen(START)) drawerLayout.closeDrawers() else { isEnabled = false; onBackPressedDispatcher.onBackPressed() } }` 或直接使用 `OnBackPressedCallback`；其他 Activity 使用 Toolbar 返回即可，避免重写废弃方法。
6. Toast 限流修复（`MyApplication.kt` / `AdvanceMethod.kt`）：

```kotlin
// MyApplication
private val lastToastTime = SparseLongArray() // 或 ConcurrentHashMap<Int, Long>
fun shouldShowToast(tag: Int): Boolean {
    if (tag == 0) return true
    val now = System.currentTimeMillis()
    val last = synchronized(lastToastTime) { lastToastTime.get(tag, 0L) }
    if (now - last <= 2000) return false
    synchronized(lastToastTime) { lastToastTime.put(tag, now) }
    return true
}
// AdvanceMethod
fun String.makeToast(duration: Int = Toast.LENGTH_SHORT, tag: Int) {
    if (MyApplication.shouldShowToast(tag)) {
        Toast.makeText(MyApplication.context, this, duration).show()
    }
}
```

   - 在 `MyApplication` 定义 `ERROR_TAG` 等常量，废弃 `lastToastTimeList` 前先同步更新 `ImportActivityTest` 的重置逻辑（`MyApplication.clearToastThrottle()`）。

**测试**

- Robolectric 使用 `@Config(qualifiers = "night")` 检查页面可启动、主色资源生效；`resizeable`/大字体下关键文本不抛异常；
- `MyApplication.shouldShowToast`：2 秒内同 tag 返回 false、不同 tag/超过 2 秒返回 true、tag ≥ 10 不越界；
- UI 测试/单元测试断言 `strings.xml` 关键文案存在（避免继续硬编码）。

---

### C8 头像与图片加载收尾（P3）

已在 A5.3/A5.4 给出代码级方案，这里列出前端侧配套项：

- 头像选择回调：`Glide` 预览使用 `uri`（自动采样），保存使用采样后的 Bitmap；保存成功后主线程隐藏 `tip`，失败 Toast 提示（配合 A3 的事件机制）；
- 头像存储文件改为 JPEG 后，首次升级需兼容旧 PNG 文件名（`header_image` 无扩展名）读取：`ImageStoreManager.getImageFile` 可依次查找 `header_image.jpg`、`header_image`，找到旧文件后按需压缩迁移为 jpg 并删除旧文件；
- `nav_header.xml` 的 `headImage` 增加 `contentDescription="头像"` 与点击提示（无障碍），固定 250dp 高大图可用 `scaleType="centerCrop"`；
- 大图解码测试：构造大尺寸图片 URI（Robolectric/真机）验证采样后宽度/高度 ≤ 1024 且无 OOM。

---

## 阶段 D：工程清理、测试与验收

### D1 依赖与构建清理（P3）

**现状**（[build.gradle.kts](file:///d:/Android%20Studio/projects/WordMemory/app/build.gradle.kts#L45-L72)、[libs.versions.toml](file:///d:/Android%20Studio/projects/WordMemory/gradle/libs.versions.toml)）

- `retrofit2:converter-gson:2.9.0` 已无任何使用处（全项目搜索无 Gson/Retrofit 引用）；若新增 App 内迁移/备份用 `org.json` 则可直接移除；若使用 Gson 需显式添加 `com.google.code.gson:gson` 而非依赖 `converter-gson`。
- `lifecycle-livedata-ktx:2.2.0` 与 `lifecycle-viewmodel-ktx:2.9.1` 版本不一致；`lifecycle-process:2.9.1` 未使用；`kotlin-parcelize` 未启用也未使用。
- Room 仍用 `kapt`，可迁移 KSP（Kotlin 2.0 推荐）：`plugins { id("com.google.devtools.ksp") version "..." }` + `ksp("androidx.room:room-compiler:2.7.2")`；迁移前确认 Kotlin/AGP 版本兼容（Kotlin 2.0.21 + KSP 2.0.21-1.0.x）。
- `buildFeatures { viewBinding = true }` 未开启；`androidx.constraintlayout` 被注释但 C1/C4 需要可启回（或保持 LinearLayout）。
- 单元测试依赖已有 Robolectric 4.13、coroutines-test 尚未声明，若 B2 测试需要 `kotlinx-coroutines-test:1.7.3` 请添加；Room migration 测试需要 `room-testing:2.7.2`。

**具体改动**

1. 整理 `libs.versions.toml`，把 Room/Glide/Coroutines/Lifecycle 版本收拢到 catalog（或至少统一版本）；
2. `build.gradle.kts`：
   - 删除未使用依赖（`converter-gson` 迁移期保留？先确认迁移代码是否使用 Gson：本方案用 `org.json`，可直接删）；
   - 统一 lifecycle 为 `2.9.1`，新增 `lifecycle-runtime-ktx:2.9.1`、`kotlinx-coroutines-test:1.7.3`（testImplementation）、`room-testing:2.7.2`（testImplementation）；
   - 开启 `buildFeatures { viewBinding = true }`，启用 `room.schemaLocation`；
   - 迁移 KSP（可选但推荐，独立提交验证）；
3. 同步更新 `gradle.properties`（如有 kapt 相关配置）、`proguard-rules.pro`（启用混淆后补充 Room/反射规则；当前 `isMinifyEnabled=false` 可暂缓）。

### D2 测试清单与验收

**需新增/更新的测试**

| 测试类 | 覆盖点 |
| --- | --- |
| `WordViewModelTest`（新增） | 搜索/收藏过滤不破坏主数据；写失败回滚/事件；事务批量替换 |
| `BookViewModelTest`（新增） | 目录增删改失败处理；重名校验；路径/统计 |
| `RepositoryTransactionTest`（新增） | `replaceWords`/`insertWordsList` 成功与失败回滚 |
| `LegacyMigrationTest`（新增） | 旧双库导入、幂等、失败恢复、WAL 读取、孤立词恢复 |
| `MigrationTest`（新增） | Room `MigrationTestHelper` 验证 v3→v4→v5 数据/外键 |
| `MainViewModelTest`（更新） | 去掉 lazy 依赖后 `setWords`/`configureIfNeeded`/状态恢复 |
| `BooksDaoTest`/`WordsDaoTest`（更新） | 根节点 `parentId=0`、`getBooksFromDir` 排除根、级联删除、Flow 查询 |
| `ImportActivityTest`（更新） | `chinese_first` 参数、空行/空词校验、确认弹窗、Toast 重置适配 |
| `MainActivityRecreationTest`（新增，Robolectric） | 旋转/重建后页面不空白、收藏位不重复翻转、翻页前输入保留 |
| `ImageStoreManagerTest`（可选） | 采样缩放最大边 1024、JPEG 保存与读取 |
| `BackupManagerTest`（可选） | 导出/导入往返一致性、版本校验、覆盖/合并模式 |

**验收检查表**

1. 打开空目录/新建目录/新增单词本/重命名/删除，重启应用后状态一致；
2. 搜索后执行批量导入、“批量修改”，未匹配单词不被误删；
3. 删除非空目录时确认框显示子项/单词数，确认后整棵子树与单词级联删除；根目录不可删除；
4. 批量导入/批量修改中途失败不丢原数据；快速连续点击收藏/删除不出现内存与数据库不一致；
5. 旧版 `main` 数据库（含 WAL）首次升级自动迁移，数量/顺序/收藏状态一致；重复启动不重复导入；模拟失败可重试；
6. 旋转/切深色/切字体大小后主界面不空白、输入不丢、收藏位不翻倍；
7. 从目录打开单词本后返回回到目录页；面包屑/空状态/搜索/复制导入提示可用；
8. 所有房间迁移 `foreign_key_check` 为空，`./gradlew testDebugUnitTest` 全绿，CI 工作流通过。

---

## 附：建议提交拆分（便于 review 与回滚）

1. `fix: 移除 Adapter 对 ViewModel 列表的原地过滤`（A1）
2. `fix: 批量替换与插入改用 Room 事务`（A2）
3. `fix: 写操作串行化与错误事件`（A3）
4. `fix: 根节点自引用并补外键测试`（A4）
5. `fix: 主界面状态恢复与输入保存`（A5）
6. `feat: App 内旧库自动迁移与启动页`（A6）
7. `refactor: Node 模型与目录统计/删除提示`（B1+C1 部分）
8. `refactor: Flow 单一数据源与 UiState`（B2）
9. `refactor: Intent 契约与返回栈修复`（B3）
10. `chore: schema 导出与迁移测试`（B4）
11. `feat: 备份恢复与撤销删除`（B4）
12. `feat: 收藏列表与导入交互优化`（C5+C6）
13. `style: 主题/无障碍/边到边/图片压缩`（C4+C7+C8）
14. `chore: 依赖与构建清理、测试补齐`（D1+D2）

