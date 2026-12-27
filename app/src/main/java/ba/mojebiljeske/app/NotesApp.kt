package ba.mojebiljeske.app

import android.app.Application
import android.content.Context
import ba.mojebiljeske.app.data.Drawings
import ba.mojebiljeske.app.data.PrefsStore
import ba.mojebiljeske.app.data.Repository

class NotesApp : Application() {
    val repository by lazy { Repository(this) }
    val drawings by lazy { Drawings(this) }
    val prefs by lazy { PrefsStore(this) }
}

val Context.app get() = applicationContext as NotesApp
