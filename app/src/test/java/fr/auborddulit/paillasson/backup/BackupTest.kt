package fr.auborddulit.paillasson.backup

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {

    private val prefs: Map<String, Any> = mapOf(
        "cols" to 7,
        "home_labels" to false,
        "theme" to "wallpaper",
        "drawer_bg_color" to 0x040404,
        "big" to 1234567890123L,
        "scale" to 0.5f,
        "hidden_apps" to setOf("com.instagram.android/x.Main", "com.facebook.pages.app/y.Login"),
    )

    @Test
    fun roundTripKeepsTypesAndValues() {
        val layout = JSONArray().put(
            JSONObject().put("id", 1).put("type", "drawer").put("x", 6).put("y", 13).put("w", 1).put("h", 1),
        )
        val text = Backup.encode(layout, prefs, "0.4.1", "2026-12-06T20:30")
        val back = Backup.decode(text)

        assertEquals(prefs, back.prefs)
        assertEquals("2026-12-06T20:30", back.exported)
        assertEquals(1, back.layout.length())
        assertEquals("drawer", back.layout.getJSONObject(0).getString("type"))
    }

    @Test
    fun unknownPrefTypesAreSkipped() {
        val o = JSONObject()
            .put("ok", JSONObject().put("t", "int").put("v", 3))
            .put("weird", JSONObject().put("t", "color").put("v", "red"))
            .put("broken", JSONObject().put("t", "int").put("v", "pas un nombre"))
        assertEquals(mapOf("ok" to 3), Backup.decodePrefs(o))
    }

    @Test
    fun rejectsOtherFiles() {
        fun reason(text: String) = assertThrows(Backup.BackupException::class.java) { Backup.decode(text) }.reason
        assertEquals(Backup.BackupException.Reason.NOT_A_BACKUP, reason("pas du json"))
        assertEquals(Backup.BackupException.Reason.NOT_A_BACKUP, reason("""{"format":"neo","version":1}"""))
        assertEquals(Backup.BackupException.Reason.TOO_NEW, reason("""{"format":"paillasson","version":99}"""))
    }

    @Test
    fun missingPartsGiveEmptyContent() {
        val back = Backup.decode("""{"format":"paillasson","version":1}""")
        assertEquals(0, back.layout.length())
        assertTrue(back.prefs.isEmpty())
    }
}
