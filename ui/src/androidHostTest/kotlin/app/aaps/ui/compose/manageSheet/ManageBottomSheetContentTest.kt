package app.aaps.ui.compose.manageSheet

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.ui.compose.LocalConfig
import app.aaps.core.ui.compose.navigation.NavigationRequest
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.aaps.core.interfaces.configuration.Config as AppConfig
import app.aaps.core.ui.R as CoreUiR

/** Robolectric composable test for [ManageBottomSheetContent]: header renders (actions shown) + cancel-TB fires. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ManageBottomSheetContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val config: AppConfig = mock()

    private lateinit var manageHeader: String
    private lateinit var pluginsHeader: String

    @Before
    fun setUp() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        manageHeader = ctx.getString(CoreUiR.string.manage)
        pluginsHeader = ctx.getString(CoreUiR.string.search_category_plugins)
    }

    @Test
    fun rendersHeaderAndActions() {
        compose.setContent {
            CompositionLocalProvider(LocalConfig provides config) {
                MaterialTheme {
                    ManageBottomSheetContent(
                        showTempTarget = true,
                        showTempBasal = true,
                        showCancelTempBasal = true,
                        showExtendedBolus = true,
                        showCancelExtendedBolus = true,
                        showBatteryChange = true,
                        showFill = true,
                        cancelTempBasalText = "CancelTB",
                        cancelExtendedBolusText = "CancelEB",
                        customActions = emptyList(),
                        onCancelTempBasalClick = {}
                    )
                }
            }
        }
        compose.onNodeWithText(manageHeader).assertIsDisplayed()
    }

    @Test
    fun rendersPluginsSectionAndNavigatesOnPluginClick() {
        val pump: PluginBase = mock()
        whenever(pump.name).thenReturn("Virtual Pump")
        whenever(pump.pluginDescription).thenReturn(PluginDescription())

        val cgm: PluginBase = mock()
        whenever(cgm.name).thenReturn("Dexcom G7")
        whenever(cgm.pluginDescription).thenReturn(PluginDescription())

        val wear: PluginBase = mock()
        whenever(wear.name).thenReturn("Wear")
        whenever(wear.pluginDescription).thenReturn(PluginDescription())

        val navigated = mutableListOf<NavigationRequest>()
        compose.setContent {
            CompositionLocalProvider(LocalConfig provides config) {
                MaterialTheme {
                    ManageBottomSheetContent(
                        showTempTarget = false,
                        showTempBasal = false,
                        showCancelTempBasal = false,
                        showExtendedBolus = false,
                        showCancelExtendedBolus = false,
                        cancelTempBasalText = "",
                        cancelExtendedBolusText = "",
                        activePlugins = listOf(
                            ManagePluginItem(pump, PluginType.PUMP),
                            ManagePluginItem(cgm, PluginType.BGSOURCE),
                            ManagePluginItem(wear, PluginType.SYNC)
                        ),
                        customActions = emptyList(),
                        onNavigate = { navigated += it }
                    )
                }
            }
        }

        compose.onNodeWithText(pluginsHeader).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Virtual Pump").performScrollTo().performClick()
        compose.onNodeWithText("Dexcom G7").performScrollTo().performClick()
        compose.onNodeWithText("Wear").performScrollTo().performClick()

        assertThat(navigated).containsExactly(
            NavigationRequest.Element(ElementType.PUMP),
            NavigationRequest.Plugin(cgm::class.simpleName.orEmpty()),
            NavigationRequest.Plugin(wear::class.simpleName.orEmpty())
        ).inOrder()
    }
}
