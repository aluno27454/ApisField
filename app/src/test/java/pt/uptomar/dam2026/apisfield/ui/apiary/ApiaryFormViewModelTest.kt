package pt.uptomar.dam2026.apisfield.ui.apiary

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
import pt.uptomar.dam2026.apisfield.FakeLocation
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.apiary
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.domain.model.ApiaryInput
import pt.uptomar.dam2026.apisfield.sensors.GpsFix
import pt.uptomar.dam2026.apisfield.sensors.LocationOutcome
import pt.uptomar.dam2026.apisfield.ui.common.UiText

/** Testes do [ApiaryFormViewModel]: criar, editar e apagar um apiário, e usar o GPS. */
@OptIn(ExperimentalCoroutinesApi::class)
class ApiaryFormViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val apiaries = FakeApiaries()
    private val location = FakeLocation()
    private val fix = GpsFix(latitude = 39.6036, longitude = -8.4091, accuracyMeters = 8f)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newForm(): ApiaryFormViewModel =
        ApiaryFormViewModel(apiaryId = null, apiaries, location).also { advanceUntilIdle() }

    private fun TestScope.editForm(id: Int = 4): ApiaryFormViewModel =
        ApiaryFormViewModel(apiaryId = id, apiaries, location).also { advanceUntilIdle() }

    // ---- Abrir ----

    @Test
    fun newApiaryStartsEmpty() = runTest(dispatcher) {
        val state = newForm().state.value

        assertFalse(state.isEditing)
        assertFalse(state.isLoading)
        assertNull(state.fill)
    }

    @Test
    fun editLoadsTheApiaryAndFillsTheFields() = runTest(dispatcher) {
        apiaries.one = ApiResult.Success(apiary(id = 4, name = "Apiário da Serra").copy(label = "Serra"))

        val state = editForm().state.value

        assertTrue(state.isEditing)
        assertFalse(state.isLoading)
        assertEquals(ApiaryFill("Apiário da Serra", "Serra", "39.600000", "-8.400000"), state.fill)
    }

    @Test
    fun fieldsAreFilledOnlyOnce() = runTest(dispatcher) {
        val vm = editForm()

        vm.fillDone()

        assertNull(vm.state.value.fill)
    }

    @Test
    fun editShowsTheErrorWhenLoadingFails() = runTest(dispatcher) {
        apiaries.one = ApiResult.Failure(ApiError.NoConnection)

        val vm = editForm()
        assertEquals(R.string.error_no_connection, vm.state.value.loadError)

        apiaries.one = ApiResult.Success(apiary(id = 4))
        vm.retryLoad()
        advanceUntilIdle()
        assertNull(vm.state.value.loadError)
    }

    // ---- Gravar ----

    @Test
    fun invalidFieldsAreNotSent() = runTest(dispatcher) {
        val vm = newForm()

        vm.save(name = "A", label = "a".repeat(101), latitude = "95", longitude = "")
        advanceUntilIdle()

        val errors = vm.state.value.errors
        assertEquals(UiText.Resource(R.string.field_name_length), errors[ApiaryField.NAME])
        assertEquals(UiText.Resource(R.string.field_label_length), errors[ApiaryField.LABEL])
        assertEquals(UiText.Resource(R.string.field_latitude_invalid), errors[ApiaryField.LATITUDE])
        assertEquals(UiText.Resource(R.string.field_required), errors[ApiaryField.LONGITUDE])
        assertTrue(apiaries.created.isEmpty())
    }

    @Test
    fun newApiaryIsCreated() = runTest(dispatcher) {
        val created = apiary(id = 9)
        apiaries.saved = ApiResult.Success(created)
        val vm = newForm()

        vm.save(name = " Apiário Novo ", label = " Tomar ", latitude = "39,6036", longitude = "-8.4091")
        advanceUntilIdle()

        assertEquals(listOf(ApiaryInput("Apiário Novo", "Tomar", 39.6036, -8.4091)), apiaries.created)
        assertEquals(FormDone.Saved(created), vm.state.value.done)
    }

    @Test
    fun editedApiaryIsUpdated() = runTest(dispatcher) {
        val vm = editForm(id = 4)

        vm.save(name = "Apiário 4", label = "", latitude = "39.6", longitude = "-8.4")
        advanceUntilIdle()

        assertEquals(listOf(4 to ApiaryInput("Apiário 4", "", 39.6, -8.4)), apiaries.updated)
        assertTrue(apiaries.created.isEmpty())
    }

    @Test
    fun failedSaveShowsTheMessageAndAllowsAnotherTry() = runTest(dispatcher) {
        apiaries.saved = ApiResult.Failure(ApiError.NoConnection)
        val vm = newForm()

        vm.save(name = "Apiário", label = "", latitude = "39.6", longitude = "-8.4")
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(UiText.Resource(R.string.error_no_connection), state.message)
        assertFalse(state.isSubmitting)
        assertNull(state.done)
    }

    @Test
    fun apiValidationErrorsGoToTheirFields() = runTest(dispatcher) {
        apiaries.saved = ApiResult.Failure(
            ApiError.Validation(mapOf("latitude" to listOf("A latitude tem de estar entre -90 e 90.")))
        )
        val vm = newForm()

        vm.save(name = "Apiário", label = "", latitude = "39.6", longitude = "-8.4")
        advanceUntilIdle()

        assertEquals(
            UiText.Literal("A latitude tem de estar entre -90 e 90."),
            vm.state.value.errors[ApiaryField.LATITUDE],
        )
    }

    @Test
    fun editingAFieldClearsItsError() = runTest(dispatcher) {
        val vm = newForm()
        vm.save(name = "", label = "", latitude = "", longitude = "")

        vm.clearError(ApiaryField.NAME)

        assertNull(vm.state.value.errors[ApiaryField.NAME])
        assertEquals(setOf(ApiaryField.LATITUDE, ApiaryField.LONGITUDE), vm.state.value.errors.keys)
    }

    // ---- GPS ----

    @Test
    fun gpsFillsTheCoordinatesAndShowsTheAccuracy() = runTest(dispatcher) {
        location.outcome = LocationOutcome.Found(fix)
        val vm = newForm()

        vm.locate()
        assertEquals(GpsStatus.Locating, vm.state.value.gps)
        advanceUntilIdle()

        assertEquals(GpsStatus.Found(fix), vm.state.value.gps)
        assertEquals(ApiaryFill(latitude = "39.603600", longitude = "-8.409100"), vm.state.value.fill)
    }

    @Test
    fun approximateLocationOnlyIsMarkedAsSuch() = runTest(dispatcher) {
        // Só com a localização aproximada a precisão anda pelos 2 km: tentar outra vez não ajuda.
        val approximate = fix.copy(accuracyMeters = 2000f)
        location.outcome = LocationOutcome.Found(approximate)
        val vm = newForm()

        vm.locate(approximateOnly = true)
        advanceUntilIdle()

        assertEquals(GpsStatus.Found(approximate, isApproximate = true), vm.state.value.gps)
    }

    @Test
    fun gpsProblemsHaveTheirOwnMessage() = runTest(dispatcher) {
        val vm = newForm()
        val cases = mapOf(
            LocationOutcome.PermissionDenied to R.string.apiary_form_gps_denied,
            LocationOutcome.LocationOff to R.string.apiary_form_gps_off,
            LocationOutcome.Unavailable to R.string.apiary_form_gps_unavailable,
        )

        for ((outcome, message) in cases) {
            location.outcome = outcome
            vm.locate()
            advanceUntilIdle()
            assertEquals(GpsStatus.Failed(message), vm.state.value.gps)
            assertNull(vm.state.value.fill)
        }
    }

    @Test
    fun refusingThePermissionExplainsTheManualAlternative() = runTest(dispatcher) {
        val vm = newForm()

        vm.permissionDenied()

        assertEquals(GpsStatus.Failed(R.string.apiary_form_gps_denied), vm.state.value.gps)
        assertEquals(0, location.calls)
    }

    @Test
    fun aSecondTapWhileLocatingIsIgnored() = runTest(dispatcher) {
        location.outcome = LocationOutcome.Found(fix)
        val vm = newForm()

        vm.locate()
        vm.locate()
        advanceUntilIdle()

        assertEquals(1, location.calls)
    }

    @Test
    fun typingCoordinatesHidesTheGpsAccuracy() = runTest(dispatcher) {
        location.outcome = LocationOutcome.Found(fix)
        val vm = newForm()
        vm.locate()
        advanceUntilIdle()

        vm.coordinatesEdited()

        assertEquals(GpsStatus.Idle, vm.state.value.gps)
    }

    // ---- Apagar ----

    @Test
    fun apiaryWithHivesIsNotDeleted() = runTest(dispatcher) {
        apiaries.one = ApiResult.Success(apiary(id = 4, hives = 2))
        val vm = editForm()

        vm.delete()
        advanceUntilIdle()

        assertTrue(vm.state.value.showHasHives)
        assertTrue(apiaries.deletedIds.isEmpty())

        vm.hasHivesShown()
        assertFalse(vm.state.value.showHasHives)
    }

    @Test
    fun emptyApiaryIsDeleted() = runTest(dispatcher) {
        apiaries.one = ApiResult.Success(apiary(id = 4, hives = 0))
        val vm = editForm()

        vm.delete()
        advanceUntilIdle()

        assertEquals(listOf(4), apiaries.deletedIds)
        assertEquals(FormDone.Deleted, vm.state.value.done)
    }

    @Test
    fun conflictOnDeleteMeansTheApiaryHasHivesAfterAll() = runTest(dispatcher) {
        // Alguém pode ter criado uma colmeia neste apiário depois de o formulário abrir.
        apiaries.one = ApiResult.Success(apiary(id = 4, hives = 0))
        apiaries.deleted = ApiResult.Failure(ApiError.Conflict)
        val vm = editForm()

        vm.delete()
        advanceUntilIdle()

        assertTrue(vm.state.value.showHasHives)
        assertNull(vm.state.value.done)
        assertFalse(vm.state.value.isSubmitting)
    }
}
