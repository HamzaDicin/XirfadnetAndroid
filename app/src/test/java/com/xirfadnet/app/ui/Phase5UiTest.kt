package com.xirfadnet.app.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.ui.components.budgetText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.tenders.statusLabel
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class Phase5UiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun statusChangeMessageTranslatesTheStatus() {
        compose.setContent { XirfadNetTheme { Text(Txt.tenders_statusChanged(UiText.Res(statusLabel(TenderStatus.Awarded))).asString()) } }
        compose.onNodeWithText("Status changed to “Awarded”").assertIsDisplayed()
    }

    @Test fun budgetWithoutAmountsIsOpen() {
        compose.setContent { XirfadNetTheme { Text(budgetText(null, null, currentLanguage())) } }
        compose.onNodeWithText("Budget to discuss").assertIsDisplayed()
    }

    @Test fun budgetRangeShowsMinimumFirst() {
        compose.setContent { XirfadNetTheme { Text(budgetText(1000, 5000, currentLanguage())) } }
        compose.onNodeWithText("1,000 – 5,000 DJF", substring = true).assertIsDisplayed()
    }

    @Test fun managePrivateNoticeExists() {
        compose.setContent { XirfadNetTheme { Text(UiText.Res(R.string.tenders_manageInvalid).asString()) } }
        compose.onNodeWithText("link", substring = true, ignoreCase = true).assertIsDisplayed()
    }
}
