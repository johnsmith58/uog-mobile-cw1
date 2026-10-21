package com.example.eventmanager

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class SessionFlowTest {
    @Test fun addEditSearchAndDeleteSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val eventId = EventDatabase(context).use { db ->
            db.save(Event("Session flow ${System.nanoTime()}", LocalDate.of(2028, 5, 18), "Hall", "Union", "Conference"))
            db.getAll().first().id
        }
        try {
            ActivityScenario.launch<EventDetailActivity>(Intent(context, EventDetailActivity::class.java).putExtra("event_id", eventId)).use {
                onView(withId(R.id.addSessionButton)).perform(scrollTo(), click())
                onView(withId(R.id.saveSessionButton)).perform(scrollTo(), click())
                onView(withId(R.id.sessionNameInput)).check(matches(hasErrorText("Please enter the session name")))
                onView(withId(R.id.sessionNameInput)).perform(scrollTo(), replaceText("Opening keynote"))
                onView(withId(R.id.sessionTimeInput)).perform(scrollTo(), click())
                onView(withId(android.R.id.button2)).perform(click())
                onView(withId(R.id.sessionTimeInput)).check(matches(withText("")))
                onView(withId(R.id.sessionTimeInput)).perform(scrollTo(), replaceText("25:00"), closeSoftKeyboard())
                onView(withId(R.id.saveSessionButton)).perform(scrollTo(), click())
                onView(withId(R.id.sessionTimeInput)).check(matches(hasErrorText("Enter a valid time in HH:MM format (00:00–23:59).")))
                onView(withId(R.id.sessionTimeInput)).perform(scrollTo(), replaceText("09:30"), closeSoftKeyboard(), click())
                onView(withId(android.R.id.button1)).perform(click())
                onView(withId(R.id.sessionTimeInput)).check(matches(withText("09:30")))
                onView(withId(R.id.saveSessionButton)).perform(scrollTo(), click())
                onView(withText(R.string.review_session)).check(matches(isDisplayed()))
                onView(withText(R.string.edit)).perform(click())
                onView(withId(R.id.sessionNameInput)).perform(scrollTo()).check(matches(withText("Opening keynote")))
                onView(withId(R.id.saveSessionButton)).perform(scrollTo(), click())
                onView(withText(R.string.confirm_save)).perform(click())
                onView(withText("Opening keynote")).perform(scrollTo()).check(matches(isDisplayed()))
                onView(withText(R.string.edit)).perform(scrollTo(), click())
                onView(withId(R.id.sessionNameInput)).perform(scrollTo(), replaceText("Updated keynote"), closeSoftKeyboard())
                onView(withId(R.id.saveSessionButton)).perform(scrollTo(), click())
                onView(withText(R.string.confirm_save)).perform(click())
                onView(withId(R.id.sessionSearchInput)).perform(scrollTo(), replaceText("updated"), closeSoftKeyboard())
                onView(withText("Updated keynote")).perform(scrollTo()).check(matches(isDisplayed()))
                onView(withText(R.string.delete)).perform(scrollTo(), click())
                onView(withId(android.R.id.button1)).perform(click())
                onView(withText(R.string.empty_sessions)).check(matches(isDisplayed()))
            }
        } finally { EventDatabase(context).use { it.delete(eventId) } }
    }
}
