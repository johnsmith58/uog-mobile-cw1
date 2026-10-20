package com.example.eventmanager

import android.content.Intent
import android.content.ContentValues
import android.provider.MediaStore
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class EventPhotosTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun photo(): String {
        val input = File(context.cacheDir, "photo-test-${System.nanoTime()}.png")
        val bitmap = Bitmap.createBitmap(1800, 900, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(75, 110, 230))
        try {
            input.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return EventPhotos.import(context, Uri.fromFile(input))
        } finally { bitmap.recycle(); input.delete() }
    }

    @Test fun photosAreResizedPersistedAndIncludedInUpload() {
        val name = "photos-${System.nanoTime()}.db"
        val photo = photo()
        try {
            val image = BitmapFactory.decodeFile(EventPhotos.file(context, photo).path)
            assertEquals(1280, image.width)
            assertEquals(640, image.height)
            image.recycle()
            assertTrue(EventPhotos.file(context, photo).length() <= 512 * 1024)
            EventDatabase(context, name).use { db ->
                assertTrue(db.save(Event("Photos", LocalDate.of(2028, 5, 18), "Hall", "Union", "Social",
                    coverImage = photo, galleryImages = listOf(photo))))
            }
            EventDatabase(context, name).use { db ->
                val event = db.getAll().single()
                assertEquals(photo, event.coverImage)
                assertEquals(listOf(photo), event.galleryImages)
                val snapshot = CloudSync.createSnapshot(context, name).getJSONArray("events").getJSONObject(0)
                val cover = snapshot.getJSONObject("cover_image")
                assertEquals("image/jpeg", cover.getString("mime_type"))
                val bytes = android.util.Base64.decode(cover.getString("data"), android.util.Base64.DEFAULT)
                assertArrayEquals(EventPhotos.file(context, photo).readBytes(), bytes)
                assertEquals(photo, snapshot.getJSONArray("gallery_images").getJSONObject(0).getString("name"))
                // Removing photos persists independently of the original gallery provider.
                assertTrue(db.save(event.copy(coverImage = "", galleryImages = emptyList())))
                val cleared = CloudSync.createSnapshot(context, name).getJSONArray("events").getJSONObject(0)
                assertTrue(cleared.isNull("cover_image"))
                assertEquals(0, cleared.getJSONArray("gallery_images").length())
            }
        } finally { context.deleteDatabase(name); EventPhotos.file(context, photo).delete() }
    }

    @Test fun versionFourMigrationRetainsRecordsWithEmptyPhotos() {
        val name = "photo-migration-${System.nanoTime()}.db"
        try {
            context.openOrCreateDatabase(name, 0, null).use { db ->
                db.execSQL("""CREATE TABLE events(id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL, date TEXT NOT NULL, location TEXT NOT NULL,
                    organiser TEXT NOT NULL, type TEXT NOT NULL, status TEXT NOT NULL,
                    description TEXT NOT NULL DEFAULT '', contact_email TEXT NOT NULL DEFAULT '',
                    contact_phone TEXT NOT NULL DEFAULT '', created_at TEXT, updated_at TEXT, deleted_at TEXT)""")
                db.execSQL("INSERT INTO events(name,date,location,organiser,type,status) VALUES('Existing','2028-05-18','Hall','Union','Social','Upcoming')")
                db.version = 4
            }
            EventDatabase(context, name).use { db ->
                val event = db.getAll().single()
                assertEquals("Existing", event.name)
                assertEquals("", event.coverImage)
                assertTrue(event.galleryImages.isEmpty())
                assertEquals(5, db.readableDatabase.version)
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun editFormKeepsPhotosOnRotationAndAllowsRemoval() {
        val photo = photo()
        var id = 0L
        try {
            EventDatabase(context).use { db ->
                val title = "Photo form ${System.nanoTime()}"
                db.save(Event(title, LocalDate.of(2028, 5, 18), "Convention Centre", "Design Circle", "Conference",
                    coverImage = photo, galleryImages = listOf(photo, photo, photo)))
                id = db.getAll().first { it.name == title }.id
            }
            ActivityScenario.launch<AddEventActivity>(Intent(context, AddEventActivity::class.java).putExtra("event_id", id)).use { scenario ->
                onView(withText(R.string.event_essentials)).check(matches(isDisplayed()))
                screenshot("event-essentials.png")
                scenario.recreate()
                onView(withId(R.id.pickCoverButton)).perform(scrollTo())
                onView(withId(R.id.coverPreview)).check(matches(isDisplayed()))
                scenario.onActivity { activity ->
                    val cover = activity.findViewById<android.view.View>(R.id.pickCoverButton)
                    val card = cover.parent.parent as android.view.View
                    activity.findViewById<android.widget.ScrollView>(R.id.eventFormScroll).scrollTo(0, card.top - 80)
                }
                screenshot("event-more-details.png")
                onView(withId(R.id.galleryCount)).check(matches(withText("3/8 photos")))
                onView(withId(R.id.removeCoverButton)).perform(click())
                scenario.recreate()
                onView(withId(R.id.pickCoverButton)).perform(scrollTo())
                onView(withId(R.id.coverPlaceholder)).check(matches(isDisplayed()))
                onView(withId(R.id.submitButton)).perform(scrollTo(), click())
                onView(withText(R.string.confirm_save)).perform(click())
            }
            EventDatabase(context).use { db ->
                assertEquals("", db.getById(id)!!.coverImage)
                assertEquals(3, db.getById(id)!!.galleryImages.size)
            }
        } finally {
            if (id != 0L) EventDatabase(context).use { it.delete(id) }
            EventPhotos.file(context, photo).delete()
        }
    }

    private fun screenshot(name: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(200, 3000)
        android.os.SystemClock.sleep(300)
        val bitmap = automation.takeScreenshot() ?: return
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "image/png")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/EventManagerQA")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
        try { context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { bitmap.recycle() }
    }
}
