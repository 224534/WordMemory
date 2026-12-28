package com.sunnyweather.wordmemory

// Toast 有关常数
object Toast {
    const val NO_LAST_TAG = 1 // “没有上一个了”
    const val NO_NEXT_TAG = 2 // “没有下一个了”
    const val INPUT_RIGHT_PLACE_TAG = 3 // “请输入正确的位置”
    const val TO_BOOK_ADD_TAG = 4 // “请前往单词本添加”
    const val CHECK_FORMAT_TAG = 5 // “请检查输入格式”
}

object IntentKeys {
    const val BOOK_ID = "book_id"
    const val BOOK_NAME = "book_name"
    const val LIKE = "like"
    const val WORD_ID = "id"
    const val WORD = "word"
    const val TRANSLATE = "translate"
    const val IS_FILE = "is_file"
    const val IMPORT_TEXT = "import_text"
    const val DELETE_ALL = "delete_all"
    const val TEXT_NOW = "text_now"
}

object NodeIds {
    // 注意id全部是Long
    const val ROOT = 0L
    const val BOOK_ID_NOT_SET = -2L
    const val WORD_ID_NOT_SET = -1L
}