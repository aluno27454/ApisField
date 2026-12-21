package pt.uptomar.dam2026.apisfield.ui.hive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pt.uptomar.dam2026.apisfield.FakeApiaries
import pt.uptomar.dam2026.apisfield.FakeHives
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.apiary
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.model.HiveInput
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.hive
import pt.uptomar.dam2026.apisfield.ui.common.UiText

/** Testes do [HiveFormViewModel]: criar, editar (incluindo mudar de apiário) e apagar uma colmeia. */
@OptIn(ExperimentalCoroutinesApi::class)
class HiveFormViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val hives = FakeHives()
    private val apiaries = FakeApiaries(
        ApiResult.Success(listOf(apiary(1, name = "Nabão"), apiary(2, name = "Paialvo"), apiary(3, name = "Olalhas")))
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newForm(apiaryId: Int? = null): HiveFormViewModel =
        HiveFormViewModel(hiveId = null, initialApiaryId = apiaryId, hives, apiaries).also { advanceUntilIdle() }

    private fun TestScope.editForm(id: Int = 5): HiveFormViewModel =
        HiveFormViewModel(hiveId = id, initialApiaryId = null, hives, apiaries).also { advanceUntilIdle() }

    // ---- Abrir ----

    @Test
    fun newHiveStartsEmptyWithTheStarterModelAndAllApiaries() = runTest(dispatcher) {
        val state = newForm().state.value

        assertFalse(state.isEditing)
        assertFalse(state.isLoading)
        assertNull(state.nameFill)
        assertEquals(HiveModel.STARTER, state.model)
        assertNull(state.apiaryId)
        assertEquals(listOf("Nabão", "Paialvo", "Olalhas"), state.apiaries.map { it.name })
    }

    @Test
    fun creatingFromAnApiaryAlreadyHasItChosen() = runTest(dispatcher) {
        assertEquals(2, newForm(apiaryId = 2).state.value.apiaryId)
    }

    @Test
    fun anApiaryThatIsNotInTheListIsNotChosen() = runTest(dispatcher) {
        assertNull(newForm(apiaryId = 99).state.value.apiaryId)
    }

    @Test
    fun editLoadsTheHive() = runTest(dispatcher) {
        hives.hive = ApiResult.Success(hive(id = 5, name = "Rosmaninho", apiary = 3).copy(model = HiveModel.PRO))

        val state = editForm().state.value

        assertTrue(state.isEditing)
        assertEquals("Rosmaninho", state.nameFill)
        assertEquals(HiveModel.PRO, state.model)
        assertEquals(3, state.apiaryId)
        assertEquals(listOf(5), hives.requestedIds)
    }

    @Test
    fun theNameIsFilledOnlyOnce() = runTest(dispatcher) {
        hives.hive = ApiResult.Success(hive(id = 5))
        val vm = editForm()

        vm.nameFilled()

        assertNull(vm.state.value.nameFill)
    }

    @Test
    fun aHiveCanOnlyMoveToApiariesOfTheSameOwner() = runTest(dispatcher) {
        // O administrador vê os apiários de todos, mas a API só aceita os do dono da colmeia.
        apiaries.list = ApiResult.Success(listOf(apiary(1), apiary(2).copy(ownerId = 7), apiary(3)))
        hives.hive = ApiResult.Success(hive(id = 5, apiary = 1))

        assertEquals(listOf(1, 3), editForm().state.value.apiaries.map { it.id })
    }

    @Test
    fun withoutTheApiariesTheFormDoesNotOpen() = runTest(dispatcher) {
        apiaries.list = ApiResult.Failure(ApiError.NoConnection)

        val state = newForm().state.value

        assertEquals(R.string.error_no_connection, state.loadError)
    }

    @Test
    fun aHiveThatFailsToLoadCanBeRetried() = runTest(dispatcher) {
        hives.hive = ApiResult.Failure(ApiError.NoConnection)
        val vm = editForm()
        assertEquals(R.string.error_no_connection, vm.state.value.loadError)

        hives.hive = ApiResult.Success(hive(id = 5, name = "Rosmaninho"))
        vm.retryLoad()
        advanceUntilIdle()

        assertNull(vm.state.value.loadError)
        assertEquals("Rosmaninho", vm.state.value.nameFill)
    }

    // ---- Gravar ----

    @Test
    fun emptyFormShowsAnErrorOnEachField() = runTest(dispatcher) {
        val vm = newForm()

        vm.save("")

        assertEquals(setOf(HiveField.NAME, HiveField.APIARY), vm.state.value.errors.keys)
        assertTrue(hives.created.isEmpty())
    }

    @Test
    fun createsTheHiveWithTheChosenModelAndApiary() = runTest(dispatcher) {
        val vm = newForm(apiaryId = 1)
        vm.selectModel(HiveModel.PRO)

        vm.save("  Rosmaninho ")
        advanceUntilIdle()

        assertEquals(listOf(HiveInput("Rosmaninho", HiveModel.PRO, 1)), hives.created)
        assertTrue(vm.state.value.done is HiveFormDone.Saved)
    }

    @Test
    fun movingToAnotherApiaryIsJustChoosingIt() = runTest(dispatcher) {
        hives.hive = ApiResult.Success(hive(id = 5, name = "Carvalhal", apiary = 1))
        val vm = editForm()

        vm.selectApiary(3)
        vm.save("Carvalhal")
        advanceUntilIdle()

        assertEquals(listOf(5 to HiveInput("Carvalhal", HiveModel.STARTER, 3)), hives.updated)
    }

    @Test
    fun choosingAnApiaryClearsItsError() = runTest(dispatcher) {
        val vm = newForm()
        vm.save("Rosmaninho")
        assertTrue(HiveField.APIARY in vm.state.value.errors)

        vm.selectApiary(2)

        assertFalse(HiveField.APIARY in vm.state.value.errors)
    }

    @Test
    fun apiValidationErrorsGoToTheirFields() = runTest(dispatcher) {
        hives.saved = ApiResult.Failure(ApiError.Validation(mapOf("apiaryId" to listOf("O apiário não existe ou não é teu."))))
        val vm = newForm(apiaryId = 1)

        vm.save("Rosmaninho")
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(UiText.Literal("O apiário não existe ou não é teu."), state.errors[HiveField.APIARY])
        assertFalse(state.isSubmitting)
        assertNull(state.done)
    }

    @Test
    fun withoutNetworkTheFormStaysWithAMessage() = runTest(dispatcher) {
        hives.saved = ApiResult.Failure(ApiError.NoConnection)
        val vm = newForm(apiaryId = 1)

        vm.save("Rosmaninho")
        advanceUntilIdle()

        assertEquals(UiText.Resource(R.string.error_no_connection), vm.state.value.message)
        assertNull(vm.state.value.done)
    }

    // ---- Apagar ----

    @Test
    fun deleteRemovesTheHive() = runTest(dispatcher) {
        hives.hive = ApiResult.Success(hive(id = 5))
        val vm = editForm()

        vm.delete()
        advanceUntilIdle()

        assertEquals(listOf(5), hives.deletedIds)
        assertEquals(HiveFormDone.Deleted, vm.state.value.done)
    }

    @Test
    fun aHiveAlreadyDeletedElsewhereCountsAsDeleted() = runTest(dispatcher) {
        hives.hive = ApiResult.Success(hive(id = 5))
        hives.deleted = ApiResult.Failure(ApiError.NotFound)
        val vm = editForm()

        vm.delete()
        advanceUntilIdle()

        assertEquals(HiveFormDone.Deleted, vm.state.value.done)
    }

    @Test
    fun deleteWithoutNetworkKeepsTheHive() = runTest(dispatcher) {
        hives.hive = ApiResult.Success(hive(id = 5))
        hives.deleted = ApiResult.Failure(ApiError.NoConnection)
        val vm = editForm()

        vm.delete()
        advanceUntilIdle()

        assertNull(vm.state.value.done)
        assertEquals(UiText.Resource(R.string.error_no_connection), vm.state.value.message)
    }
}
