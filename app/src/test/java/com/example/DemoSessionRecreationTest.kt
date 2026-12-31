package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.example.core.datastore.ThemeMode
import com.example.domain.model.UserRole
import com.example.ui.demo.DemoTab
import com.example.ui.demo.DemoViewModel
import com.example.ui.demo.DemoWorkspace
import com.example.ui.theme.WardVoterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * MW-03 (JVM half), fold / rotate case. `MainActivity` declares no `configChanges`, so an orientation or
 * screen-size change recreates the Activity. The session survives that through the Activity-scoped
 * ViewModel (`viewModel()`), which is how `MainActivity` owns both `AppViewModel` and `DemoViewModel`.
 *
 * The content is attached in `onActivityCreated` on every (re)creation, which is the same place and the
 * same ownership as `MainActivity`'s own `setContent`. A test-source manifest entry cannot be used: AGP does
 * not package it into the resources APK Robolectric resolves activities from.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1300dp-h900dp")
class DemoSessionRecreationTest {

    private val mainActivityLikeContent = object : ExternalResource() {
        override fun before() {
            ApplicationProvider.getApplicationContext<Application>().registerActivityLifecycleCallbacks(
                object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                        (activity as ComponentActivity).setContent {
                            val demoViewModel: DemoViewModel = viewModel()
                            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                                DemoWorkspace(demoViewModel = demoViewModel, onExitDemoToLogin = {})
                            }
                        }
                    }

                    override fun onActivityStarted(activity: Activity) = Unit
                    override fun onActivityResumed(activity: Activity) = Unit
                    override fun onActivityPaused(activity: Activity) = Unit
                    override fun onActivityStopped(activity: Activity) = Unit
                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                    override fun onActivityDestroyed(activity: Activity) = Unit
                }
            )
        }
    }

    private val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    /** The lifecycle hook must be registered before the Compose rule launches the Activity. */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(mainActivityLikeContent).around(composeTestRule)

    @Test
    fun recreation_keepsRoleTabQueryAndTheSameViewModelInstance() {
        composeTestRule.onNodeWithTag("demo_rail_HOME").assertIsSelected()
        composeTestRule.onNodeWithTag("demo_role_chip_SUPER_ADMIN").performClick()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").performClick()
        composeTestRule.onNodeWithTag("demo_search_input").performTextInput("DEMO-REF-0002")
        composeTestRule.waitUntil(3_000) { activityViewModel().filteredRecords.value.size == 1 }

        val before = activityViewModel()
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()

        assertSame("the Activity-scoped ViewModel must be retained across recreation", before, activityViewModel())
        assertEquals(UserRole.SUPER_ADMIN, activityViewModel().simulatedRole.value)
        assertEquals(DemoTab.SEARCH, activityViewModel().selectedTab.value)
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertIsSelected()
        composeTestRule.onNodeWithTag("demo_search_input").assertIsDisplayed().assertTextContains("DEMO-REF-0002")
        composeTestRule.onNodeWithTag("demo_record_card_DEMO-REF-0002").assertIsDisplayed()
    }

    private fun activityViewModel(): DemoViewModel {
        lateinit var vm: DemoViewModel
        composeTestRule.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[DemoViewModel::class.java]
        }
        return vm
    }
}
