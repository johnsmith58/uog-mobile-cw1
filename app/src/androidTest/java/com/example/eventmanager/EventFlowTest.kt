package com.example.eventmanager

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.onData
import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import androidx.test.espresso.Espresso.pressBack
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
    fun newlyCreatedEventIsVisibleAfterFilteredSearch() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val name = "New event ${System.nanoTime()}"
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                onView(withId(R.id.eventSearchInput)).perform(replaceText("No matching event"), closeSoftKeyboard())
                onView(withId(R.id.filterButton)).perform(click())
                onView(withId(R.id.searchDateInput)).perform(replaceText("01/01/2000"))
                onView(withId(R.id.searchOrganiserInput)).perform(replaceText("Different organiser"), closeSoftKeyboard())
                onView(withId(R.id.addButton)).perform(click())
                onView(withId(R.id.nameInput)).perform(replaceText(name))
                onView(withId(R.id.dateInput)).perform(replaceText("18/05/2028"))
                onView(withId(R.id.locationInput)).perform(scrollTo(), replaceText("Hall"))
                onView(withId(R.id.organiserInput)).perform(scrollTo(), replaceText("Union"), closeSoftKeyboard())
                onView(withId(R.id.submitButton)).perform(scrollTo(), click())
                onView(withText(R.string.confirm_save)).perform(click())
                onView(withId(R.id.eventSearchInput)).check(matches(withText("")))
                onView(withId(R.id.searchDateInput)).check(matches(withText("")))
                onView(withId(R.id.searchOrganiserInput)).check(matches(withText("")))
                onView(withText(name)).check(matches(isDisplayed()))
                it.recreate()
                onView(withText(name)).check(matches(isDisplayed()))
            }
        } finally {
            EventDatabase(context).use { db -> db.getAll().filter { it.name == name }.forEach { db.delete(it.id) } }
        }
    }

    @Test
    fun advancedSearchDatePickerCanSelectAndClearDate() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.filterButton)).perform(click())
            onView(withId(R.id.searchDateInput)).perform(click())
            onView(withId(android.R.id.button2)).perform(click())
            onView(withId(R.id.searchDateInput)).check(matches(withText("")))
            onView(withId(R.id.searchDateInput)).perform(click())
            onView(withId(android.R.id.button1)).perform(click())
            onView(withId(R.id.searchDateInput)).check(matches(withText(
                LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")))))
            onView(withId(R.id.clearFiltersButton)).perform(click())
            onView(withId(R.id.searchDateInput)).check(matches(withText("")))
        }
    }

    @Test
    fun validateFormatsAndReturnFromReview() {
        ActivityScenario.launch(AddEventActivity::class.java).use {
            onView(withId(R.id.nameInput)).perform(replaceText("Review test"))
            onView(withId(R.id.dateInput)).perform(replaceText("31/02/2028"))
            onView(withId(R.id.locationInput)).perform(replaceText("Hall"))
            onView(withId(R.id.organiserInput)).perform(replaceText("Union"))
            onView(withId(R.id.emailInput)).perform(scrollTo(), replaceText("invalid"))
            onView(withId(R.id.phoneInput)).perform(scrollTo(), replaceText("123"), closeSoftKeyboard())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withId(R.id.dateInput)).check(matches(hasErrorText("Enter a real date in DD/MM/YYYY format.")))
            onView(withId(R.id.emailInput)).check(matches(hasErrorText("Please enter a valid email address")))
            onView(withId(R.id.phoneInput)).check(matches(hasErrorText(
                "Enter a phone number with 7–15 digits, optional leading +, spaces, hyphens or parentheses.")))
            onView(withId(R.id.dateInput)).perform(scrollTo(), replaceText("29/02/2028"))
            onView(withId(R.id.emailInput)).perform(scrollTo(), replaceText(""))
            onView(withId(R.id.phoneInput)).perform(scrollTo(), replaceText(""), closeSoftKeyboard())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withText(R.string.review_event)).check(matches(isDisplayed()))
            onView(withId(android.R.id.button2)).perform(click())
            onView(withId(R.id.nameInput)).check(matches(withText("Review test")))
            onView(withId(R.id.dateInput)).check(matches(withText("29/02/2028")))
        }
    }

    @Test
    fun validateAndAddEvent() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        EventDatabase(context).use { db -> db.getAll().forEach { db.delete(it.id) } }
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.emptyMessage)).check(matches(isDisplayed()))
            onView(withId(R.id.addButton)).perform(click())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withId(R.id.nameInput)).check(matches(hasErrorText("Please enter the event name")))
            onView(withId(R.id.nameInput)).perform(scrollTo(), replaceText("Design Workshop"))
            onView(withId(R.id.locationInput)).perform(scrollTo(), replaceText("Main Hall"))
            onView(withId(R.id.organiserInput)).perform(scrollTo(), replaceText("Student Union"), closeSoftKeyboard())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withId(R.id.dateInput)).check(matches(hasErrorText("Please enter the event date")))
            onView(withId(R.id.dateInput)).perform(scrollTo(), click())
            onView(withId(android.R.id.button2)).perform(click())
            onView(withId(R.id.dateInput)).check(matches(withText("")))
            onView(withId(R.id.dateInput)).perform(click())
            onView(withId(android.R.id.button1)).perform(click())
            onView(withId(R.id.dateInput)).check(matches(withText(LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")))))
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withText(R.string.confirm_save)).perform(click())
            onView(withId(R.id.eventName)).check(matches(withText("Design Workshop")))
            onView(withId(R.id.eventLocation)).check(matches(withText("Main Hall")))
            onView(withId(R.id.eventOrganiser)).check(matches(withText("Student Union")))
            onView(withId(R.id.eventType)).check(matches(withText("Conference")))
            onView(withId(R.id.eventCount)).check(matches(withText("1 event found")))
            onView(withId(R.id.eventStatus)).check(matches(withText("Upcoming")))
            it.recreate()
            onView(withId(R.id.eventName)).check(matches(withText("Design Workshop")))
            onView(withId(R.id.eventName)).perform(click())
            openActionBarOverflowOrOptionsMenu(context)
            onView(withText(R.string.edit)).perform(click())
            onView(withId(R.id.nameInput)).check(matches(withText("Design Workshop")))
            onView(withId(R.id.nameInput)).perform(replaceText("Updated Workshop"), closeSoftKeyboard())
            onView(withId(R.id.statusSpinner)).perform(scrollTo(), click())
            onData(equalTo("Completed")).perform(click())
            onView(withId(R.id.submitButton)).perform(scrollTo(), click())
            onView(withText(R.string.confirm_save)).perform(click())
            pressBack()
            onView(withId(R.id.eventName)).check(matches(withText("Updated Workshop")))
            onView(withId(R.id.eventStatus)).check(matches(withText("Completed")))
            onView(withId(R.id.eventName)).perform(click())
            openActionBarOverflowOrOptionsMenu(context)
            onView(withText(R.string.delete)).perform(click())
            onView(withId(android.R.id.button2)).perform(click())
            onView(withId(R.id.fullEventDetails)).check(matches(isDisplayed()))
            openActionBarOverflowOrOptionsMenu(context)
            onView(withText(R.string.delete)).perform(click())
            onView(withId(android.R.id.button1)).perform(click())
            onView(withId(R.id.emptyMessage)).check(matches(isDisplayed()))
        }
    }
}
