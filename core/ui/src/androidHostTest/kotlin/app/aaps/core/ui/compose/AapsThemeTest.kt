package app.aaps.core.ui.compose

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.aaps.core.keys.StringKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.ui.UiMode
import app.aaps.core.ui.compose.navigation.DarkElementColors
import app.aaps.core.ui.compose.navigation.ElementColors
import app.aaps.core.ui.compose.navigation.LightElementColors
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AapsThemeTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun trueBlackMode_appliesPureBlackCanvasWithDistinctElevationSteps() {
        val modeFlow = MutableStateFlow(UiMode.TRUE_BLACK.stringValue)
        lateinit var scheme: ColorScheme
        lateinit var generalColors: GeneralColors
        lateinit var elementColors: ElementColors
        lateinit var snackbarColors: SnackbarColors
        lateinit var profileHelperColors: ProfileHelperColors
        var isTrueBlack = false

        setThemeContent(modeFlow) {
            scheme = MaterialTheme.colorScheme
            generalColors = AapsTheme.generalColors
            elementColors = AapsTheme.elementColors
            snackbarColors = AapsTheme.snackbarColors
            profileHelperColors = AapsTheme.profileHelperColors
            isTrueBlack = AapsTheme.isTrueBlack
        }

        assertThat(isTrueBlack).isTrue()
        assertThat(scheme).isEqualTo(TrueBlackColorScheme)
        assertThat(scheme.background).isEqualTo(Color.Black)
        assertThat(scheme.surface).isEqualTo(Color.Black)
        assertThat(scheme.surfaceDim).isEqualTo(Color.Black)
        assertThat(scheme.surfaceContainerLowest).isEqualTo(Color.Black)
        assertThat(scheme.surfaceTint).isEqualTo(Color.Transparent)

        val elevationRamp = listOf(
            scheme.surfaceContainerLowest,
            scheme.surfaceContainerLow,
            scheme.surfaceContainer,
            scheme.surfaceContainerHigh,
            scheme.surfaceContainerHighest,
        )
        assertThat(elevationRamp.distinct()).hasSize(elevationRamp.size)

        assertThat(generalColors).isEqualTo(DarkGeneralColors)
        assertThat(elementColors).isEqualTo(DarkElementColors)
        assertThat(snackbarColors).isEqualTo(DarkSnackbarColors)
        assertThat(profileHelperColors).isEqualTo(DarkProfileHelperColors)
    }

    @Test
    fun darkAndLightModes_preserveExistingColorSchemes() {
        val modeFlow = MutableStateFlow(UiMode.DARK.stringValue)
        lateinit var scheme: ColorScheme
        lateinit var generalColors: GeneralColors
        lateinit var elementColors: ElementColors
        var isTrueBlack = true

        setThemeContent(modeFlow) {
            scheme = MaterialTheme.colorScheme
            generalColors = AapsTheme.generalColors
            elementColors = AapsTheme.elementColors
            isTrueBlack = AapsTheme.isTrueBlack
        }

        assertThat(isTrueBlack).isFalse()
        assertThat(scheme).isEqualTo(DarkColorScheme)
        assertThat(scheme.background).isNotEqualTo(Color.Black)
        assertThat(generalColors).isEqualTo(DarkGeneralColors)
        assertThat(elementColors).isEqualTo(DarkElementColors)

        modeFlow.value = UiMode.TRUE_BLACK.stringValue
        compose.waitForIdle()
        assertThat(isTrueBlack).isTrue()
        assertThat(scheme).isEqualTo(TrueBlackColorScheme)

        modeFlow.value = UiMode.LIGHT.stringValue
        compose.waitForIdle()
        assertThat(isTrueBlack).isFalse()
        assertThat(scheme).isEqualTo(LightColorScheme)
        assertThat(generalColors).isEqualTo(LightGeneralColors)
        assertThat(elementColors).isEqualTo(LightElementColors)
    }

    private fun setThemeContent(
        modeFlow: MutableStateFlow<String>,
        capture: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        val preferences = mock<Preferences> {
            on { observe(StringKey.GeneralDarkMode) } doReturn modeFlow
        }
        compose.setContent {
            CompositionLocalProvider(LocalPreferences provides preferences) {
                AapsTheme {
                    capture()
                }
            }
        }
        compose.waitForIdle()
    }
}
