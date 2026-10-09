package com.example.eventmanager

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.onData
import org.hamcrest.Matchers.equalTo
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class EventFlowTest {
    @Test
    fun validateAndAddEvent() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        EventDatabase(context).use { db -> db.getAll().forEach { db.delete(it.id) } }
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.emptyMessage)).check(matches(isDisplayed()))
            onView(withId(R.id.addButton)).perform(click())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withId(R.id.nameInput)).check(matches(hasErrorText("This field is required.")))
            onView(withId(R.id.nameInput)).perform(scrollTo(), replaceText("Design Workshop"))
            onView(withId(R.id.locationInput)).perform(scrollTo(), replaceText("Main Hall"))
            onView(withId(R.id.organiserInput)).perform(scrollTo(), replaceText("Student Union"), closeSoftKeyboard())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withId(R.id.dateInput)).check(matches(hasErrorText("This field is required.")))
            onView(withId(R.id.dateInput)).perform(scrollTo(), click())
            onView(withId(android.R.id.button2)).perform(click())
            onView(withId(R.id.dateInput)).check(matches(withText("")))
            onView(withId(R.id.dateInput)).perform(click())
            onView(withId(android.R.id.button1)).perform(click())
            onView(withId(R.id.dateInput)).check(matches(withText(LocalDate.now().toString())))
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withId(R.id.eventName)).check(matches(withText("Design Workshop")))
            onView(withId(R.id.eventLocation)).check(matches(withText("Location: Main Hall")))
            onView(withId(R.id.eventOrganiser)).check(matches(withText("Organiser: Student Union")))
            onView(withId(R.id.eventType)).check(matches(withText("Conference")))
            onView(withId(R.id.eventCount)).check(matches(withText("1 event found")))
            onView(withId(R.id.eventStatus)).check(matches(withText("Upcoming")))
            it.recreate()
            onView(withId(R.id.eventName)).check(matches(withText("Design Workshop")))
            onView(withId(R.id.editButton)).perform(click())
            onView(withId(R.id.nameInput)).check(matches(withText("Design Workshop")))
            onView(withId(R.id.nameInput)).perform(replaceText("Updated Workshop"), closeSoftKeyboard())
            onView(withId(R.id.statusSpinner)).perform(scrollTo(), click())
            onData(equalTo("Completed")).perform(click())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withId(R.id.eventName)).check(matches(withText("Updated Workshop")))
            onView(withId(R.id.eventStatus)).check(matches(withText("Completed")))
            onView(withId(R.id.deleteButton)).perform(click())
            onView(withId(android.R.id.button2)).perform(click())
            onView(withId(R.id.eventCount)).check(matches(withText("1 event found")))
            onView(withId(R.id.deleteButton)).perform(click())
            onView(withId(android.R.id.button1)).perform(click())
            onView(withId(R.id.emptyMessage)).check(matches(isDisplayed()))
        }
    }
}
