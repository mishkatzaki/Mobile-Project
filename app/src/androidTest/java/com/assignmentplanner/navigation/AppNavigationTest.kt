package com.assignmentplanner.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.assignmentplanner.ui.theme.AssignmentPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    @Before
    fun setUp() {
        composeRule.setContent {
            val controller = rememberNavController()
            navController = controller

            AssignmentPlannerTheme {
                AppNavigation(navController = controller)
            }
        }

        composeRule.waitForIdle()
    }

    @Test
    fun appStartsOnHomeScreen() {
        assertEquals(
            Routes.HOME,
            navController.currentDestination?.route
        )

        composeRule
            .onNodeWithText("Assignment Planner")
            .assertIsDisplayed()
    }

    @Test
    fun assistantNavigationOpensAndReturnsToHome() {
        // Arrange
        assertEquals(Routes.HOME, navController.currentDestination?.route)

        // Act
        composeRule
            .onNodeWithText("Assistant")
            .performClick()

        composeRule.waitForIdle()

        // Assert assistant route
        assertEquals(
            Routes.ASSISTANT,
            navController.currentDestination?.route
        )

        composeRule
            .onNodeWithText("Planner assistant")
            .assertIsDisplayed()

        // Act
        composeRule
            .onNodeWithText("Back")
            .performClick()

        composeRule.waitForIdle()

        // Assert home route
        assertEquals(
            Routes.HOME,
            navController.currentDestination?.route
        )
    }

    @Test
    fun addAssignmentNavigationOpensAndReturnsToHome() {
        // Arrange
        assertEquals(Routes.HOME, navController.currentDestination?.route)

        // Act
        composeRule
            .onNodeWithContentDescription("Add Assignment")
            .performClick()

        composeRule.waitForIdle()

        // Assert add route
        assertEquals(
            Routes.ADD,
            navController.currentDestination?.route
        )

        // Act
        composeRule
            .onNodeWithContentDescription("Back")
            .performClick()

        composeRule.waitForIdle()

        // Assert home route
        assertEquals(
            Routes.HOME,
            navController.currentDestination?.route
        )
    }

    @Test
    fun invalidAssignmentIdShouldNotLeaveUserOnBlankDetailsScreen() {
        // Arrange
        val invalidAssignmentId = 999999L

        // Act
        composeRule.runOnIdle {
            navController.navigate(Routes.details(invalidAssignmentId))
        }

        composeRule.waitForIdle()

        // Assert the required Member 6 behavior:
        // invalid IDs should return to Home instead of showing blank content.
        assertEquals(
            Routes.HOME,
            navController.currentDestination?.route
        )
    }
}