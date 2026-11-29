package app.aaps.ui.compose.manageSheet

import app.aaps.core.data.model.EB
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TB
import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.bolus.BatchExecutor
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.db.ProcessedTbrEbData
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.pump.Pump
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.rx.events.EventCustomActionsChanged
import app.aaps.core.interfaces.rx.events.EventInitializationChanged
import app.aaps.core.interfaces.sync.NsClient
import app.aaps.core.interfaces.sync.Sync
import app.aaps.core.interfaces.sync.Tidepool
import app.aaps.core.interfaces.sync.Wear
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.interfaces.ClientRole
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.VisibilityContext
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * A pump plugin is BOTH a [Pump] and a [PluginBase] in production. The VM casts
 * `activePlugin.activePumpInternal as PluginBase` at field init, so the returned mock must satisfy
 * both types. This test-local abstract combines them; Mockito/Objenesis bypasses the super-constructor,
 * so the `mock()` arguments are never evaluated.
 */
internal abstract class FakePumpPlugin : PluginBase(mock<PluginDescription>(), mock<AAPSLogger>(), mock<ResourceHelper>(), mock()), Pump
internal abstract class FakeNsClientPlugin : PluginBase(mock<PluginDescription>(), mock<AAPSLogger>(), mock<ResourceHelper>(), mock()), NsClient, Sync
internal abstract class FakeTidepoolPlugin : PluginBase(mock<PluginDescription>(), mock<AAPSLogger>(), mock<ResourceHelper>(), mock()), Tidepool
internal abstract class FakeWearPlugin : PluginBase(mock<PluginDescription>(), mock<AAPSLogger>(), mock<ResourceHelper>(), mock()), Wear
internal abstract class FakeOtherSyncPlugin : PluginBase(mock<PluginDescription>(), mock<AAPSLogger>(), mock<ResourceHelper>(), mock()), Sync

@OptIn(ExperimentalCoroutinesApi::class)
internal class ManageViewModelTest {

    @Mock private lateinit var rh: ResourceHelper
    @Mock private lateinit var activePlugin: ActivePlugin
    @Mock private lateinit var profileFunction: ProfileFunction
    @Mock private lateinit var loop: Loop
    @Mock private lateinit var config: Config
    @Mock private lateinit var processedTbrEbData: ProcessedTbrEbData
    @Mock private lateinit var persistenceLayer: PersistenceLayer
    @Mock private lateinit var rxBus: RxBus
    @Mock private lateinit var dateUtil: DateUtil
    @Mock private lateinit var preferences: Preferences
    @Mock private lateinit var batchExecutor: BatchExecutor
    @Mock private lateinit var nsClient: NsClient
    @Mock private lateinit var visibilityContext: VisibilityContext

    private lateinit var mainDispatcher: TestDispatcher
    private lateinit var pumpPlugin: FakePumpPlugin
    private lateinit var sut: ManageViewModel

    @BeforeEach
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        // StandardTestDispatcher DEFERS the init{}-launched refreshState() coroutine (no advanceUntilIdle),
        // so the uiState stays at ManageUiState defaults and we test the synchronous methods.
        mainDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        // setupEventListeners() builds cold flow chains synchronously in init — every source must be non-null.
        whenever(persistenceLayer.observeChanges(EB::class)).thenReturn(emptyFlow())
        whenever(persistenceLayer.observeChanges(TB::class)).thenReturn(emptyFlow())
        whenever(rxBus.toFlow(EventInitializationChanged::class)).thenReturn(emptyFlow())
        whenever(rxBus.toFlow(EventCustomActionsChanged::class)).thenReturn(emptyFlow())
        whenever(nsClient.masterOrPairedClientFlow).thenReturn(MutableStateFlow(false))
        whenever(visibilityContext.clientRole).thenReturn(ClientRole.Admin)
        // Field init casts activePumpInternal (a Pump) to PluginBase — the fake satisfies both.
        pumpPlugin = mock()
        whenever(activePlugin.activePumpInternal).thenReturn(pumpPlugin)
        val activePump: PumpWithConcentration = mock()
        whenever(activePump.pumpDescription).thenReturn(mock())
        whenever(activePlugin.activePump).thenReturn(activePump)
        runBlocking { whenever(loop.runningMode()).thenReturn(RM.Mode.CLOSED_LOOP) }
        whenever(activePlugin.getSpecificPluginsList(PluginType.BGSOURCE)).thenReturn(arrayListOf())
        whenever(activePlugin.getSpecificPluginsList(PluginType.APS)).thenReturn(arrayListOf())
        whenever(activePlugin.getSpecificPluginsList(PluginType.SYNC)).thenReturn(arrayListOf())
        sut = ManageViewModel(
            rh, activePlugin, profileFunction, loop, config, processedTbrEbData, persistenceLayer,
            rxBus, dateUtil, preferences, batchExecutor, nsClient, visibilityContext,
            CoroutineScope(UnconfinedTestDispatcher())
        )
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private inline fun <reified T : PluginBase> stubPlugin(
        type: PluginType,
        enabled: Boolean = true,
        compose: Boolean = true,
        visible: Boolean = true
    ): T = mock<T>().also {
        whenever(it.isEnabled(type)).thenReturn(enabled)
        whenever(it.hasComposeContent()).thenReturn(compose)
        whenever(it.showInList()).thenReturn(visible)
    }

    @Test
    fun `default uiState exposes ManageUiState defaults and the cast pump plugin`() {
        val state = sut.uiState.value
        // refreshState() is deferred, so these are the untouched constructor defaults.
        assertThat(state.showMutatingActions).isTrue()
        assertThat(state.showPump).isTrue()
        assertThat(state.showTempTarget).isFalse()
        assertThat(state.showTempBasal).isFalse()
        assertThat(state.activePlugins).isEmpty()
        assertThat(state.customActions).isEmpty()
        // The field-init cast succeeded and stored our fake.
        assertThat(state.pumpPlugin).isSameInstanceAs(pumpPlugin)
    }

    @Test
    fun `refreshState collects active Pump, CGM, APS, and allowlisted Sync plugins only`() = runTest(mainDispatcher) {
        val activeCgm = stubPlugin<PluginBase>(PluginType.BGSOURCE, enabled = true)
        val disabledCgm = stubPlugin<PluginBase>(PluginType.BGSOURCE, enabled = false)
        val activeAps = stubPlugin<PluginBase>(PluginType.APS, enabled = true)
        val hiddenAps = stubPlugin<PluginBase>(PluginType.APS, enabled = true, visible = false)
        val activeNsClient = stubPlugin<FakeNsClientPlugin>(PluginType.SYNC, enabled = true)
        val disabledTidepool = stubPlugin<FakeTidepoolPlugin>(PluginType.SYNC, enabled = false)
        val activeWear = stubPlugin<FakeWearPlugin>(PluginType.SYNC, enabled = true)
        val otherSync = stubPlugin<FakeOtherSyncPlugin>(PluginType.SYNC, enabled = true)

        whenever(activePlugin.getSpecificPluginsList(PluginType.BGSOURCE)).thenReturn(arrayListOf(activeCgm, disabledCgm))
        whenever(activePlugin.getSpecificPluginsList(PluginType.APS)).thenReturn(arrayListOf(activeAps, hiddenAps))
        whenever(activePlugin.getSpecificPluginsList(PluginType.SYNC)).thenReturn(
            arrayListOf(activeNsClient, disabledTidepool, activeWear, otherSync)
        )

        sut.refreshState()
        advanceUntilIdle()

        assertThat(sut.uiState.value.activePlugins).containsExactly(
            ManagePluginItem(pumpPlugin, PluginType.PUMP),
            ManagePluginItem(activeCgm, PluginType.BGSOURCE),
            ManagePluginItem(activeAps, PluginType.APS),
            ManagePluginItem(activeNsClient, PluginType.SYNC),
            ManagePluginItem(activeWear, PluginType.SYNC)
        ).inOrder()
    }

    @Test
    fun `refreshState omits Pump on client flavor while keeping active CGM and allowlisted Sync`() = runTest(mainDispatcher) {
        whenever(visibilityContext.isClient).thenReturn(true)
        val activeCgm = stubPlugin<PluginBase>(PluginType.BGSOURCE, enabled = true)
        val activeTidepool = stubPlugin<FakeTidepoolPlugin>(PluginType.SYNC, enabled = true)
        whenever(activePlugin.getSpecificPluginsList(PluginType.BGSOURCE)).thenReturn(arrayListOf(activeCgm))
        whenever(activePlugin.getSpecificPluginsList(PluginType.SYNC)).thenReturn(arrayListOf(activeTidepool))

        sut.refreshState()
        advanceUntilIdle()

        assertThat(sut.uiState.value.showPump).isFalse()
        assertThat(sut.uiState.value.activePlugins).containsExactly(
            ManagePluginItem(activeCgm, PluginType.BGSOURCE),
            ManagePluginItem(activeTidepool, PluginType.SYNC)
        ).inOrder()
    }
}
