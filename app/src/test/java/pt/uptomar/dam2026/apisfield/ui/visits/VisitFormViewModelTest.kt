package pt.uptomar.dam2026.apisfield.ui.visits

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pt.uptomar.dam2026.apisfield.FakeApiaries
import pt.uptomar.dam2026.apisfield.FakeHives
import pt.uptomar.dam2026.apisfield.FakeLocation
import pt.uptomar.dam2026.apisfield.FakeVisits
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.apiary
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.SaveResult
import pt.uptomar.dam2026.apisfield.domain.GeoPoint
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.Temperament
import pt.uptomar.dam2026.apisfield.domain.model.VisitInput
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import pt.uptomar.dam2026.apisfield.hive
import pt.uptomar.dam2026.apisfield.photoStore
import pt.uptomar.dam2026.apisfield.sensors.GpsFix
import pt.uptomar.dam2026.apisfield.sensors.LocationOutcome
import pt.uptomar.dam2026.apisfield.ui.common.UiText
import pt.uptomar.dam2026.apisfield.visit
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Testes do [VisitFormViewModel]: escolher a colmeia, validar e gravar uma visita. */
@OptIn(ExperimentalCoroutinesApi::class)
class VisitFormViewModelTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val photos by lazy { photoStore(folder.root, dispatcher) }
    private val visits = FakeVisits()
    private val hives = FakeHives()
    private val apiaries = FakeApiaries()
    private val location = FakeLocation(LocationOutcome.PermissionDenied)
    private val now = Instant.parse("2026-12-21T10:30:45Z")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        // Apiário 1 com duas colmeias, apiário 2 com duas e apiário 3 só com uma.
        hives.cachedHives.value = listOf(
            hive(1, apiary = 1), hive(2, apiary = 1), hive(3, apiary = 2), hive(4, apiary = 2), hive(5, apiary = 3),
        )
        // O apiário 1 fica a sul; o 2 e o 3 a cerca de 1,1 e 2,2 km dele, para norte.
        apiaries.cachedApiaries.value = listOf(
            apiary(1), apiary(2).copy(latitude = 39.61), apiary(3).copy(latitude = 39.62),
        )
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newForm(hiveId: Int? = null, saved: SavedStateHandle = SavedStateHandle()): VisitFormViewModel =
        VisitFormViewModel(localId = null, hiveId = hiveId, visits, hives, apiaries, location, photos, saved, now = { now }, zone = ZoneOffset.UTC)
            .also { advanceUntilIdle() }

    private fun TestScope.editForm(localId: Long = 7, saved: SavedStateHandle = SavedStateHandle()): VisitFormViewModel =
        VisitFormViewModel(localId = localId, hiveId = null, visits, hives, apiaries, location, photos, saved, now = { now }, zone = ZoneOffset.UTC)
            .also { advanceUntilIdle() }

    /** Escolhe colmeia, criação e temperamento, o mínimo para gravar. */
    private fun VisitFormViewModel.fillRequired() {
        selectApiary(FilterOption(1, "Apiário 1"))
        selectHive(FilterOption(2, "Colmeia 2"))
        selectBrood(BroodLevel.FORTE)
        selectTemperament(Temperament.CALMA)
    }

    // ---- Abrir ----

    @Test
    fun newVisitStartsNowWithoutHive() = runTest(dispatcher) {
        val state = newForm().state.value

        assertFalse(state.isEditing)
        assertEquals(Instant.parse("2026-12-21T10:30:00Z"), state.date)
        assertNull(state.hive)
        assertEquals(listOf("Apiário 1", "Apiário 2", "Apiário 3"), state.apiaries.map { it.name })
    }

    @Test
    fun openedFromAHiveComesWithItsApiaryAndHive() = runTest(dispatcher) {
        val state = newForm(hiveId = 3).state.value

        assertEquals(FilterOption(2, "Apiário 2"), state.apiary)
        assertEquals(FilterOption(3, "Colmeia 3"), state.hive)
        assertEquals(listOf(3, 4), state.hives.map { it.id })
    }

    @Test
    fun choosingAnApiaryShowsOnlyItsHives() = runTest(dispatcher) {
        val vm = newForm()

        vm.selectApiary(FilterOption(1, "Apiário 1"))

        assertEquals(listOf(1, 2), vm.state.value.hives.map { it.id })
        assertNull(vm.state.value.hive)
    }

    @Test
    fun changingApiaryDropsTheHiveOfTheOtherOne() = runTest(dispatcher) {
        val vm = newForm()
        vm.selectApiary(FilterOption(1, "Apiário 1"))
        vm.selectHive(FilterOption(1, "Colmeia 1"))

        vm.selectApiary(FilterOption(2, "Apiário 2"))

        assertNull(vm.state.value.hive)
    }

    @Test
    fun apiaryWithASingleHiveChoosesIt() = runTest(dispatcher) {
        val vm = newForm()

        vm.selectApiary(FilterOption(3, "Apiário 3"))

        assertEquals(FilterOption(5, "Colmeia 5"), vm.state.value.hive)
    }

    @Test
    fun withoutSavedHivesAsksTheApi() = runTest(dispatcher) {
        hives.cachedHives.value = emptyList()
        hives.list = ApiResult.Success(listOf(hive(8, apiary = 4)))

        val state = newForm().state.value

        assertEquals(1, hives.calls)
        assertEquals(listOf("Apiário 4"), state.apiaries.map { it.name })
        assertFalse(state.noHives)
    }

    @Test
    fun withoutSavedHivesOrConnectionSaysSo() = runTest(dispatcher) {
        hives.cachedHives.value = emptyList()
        hives.list = ApiResult.Failure(ApiError.NoConnection)

        assertTrue(newForm().state.value.noHives)
    }

    // ---- Data ----

    @Test
    fun choosingADayKeepsTheTimeAndChoosingATimeKeepsTheDay() = runTest(dispatcher) {
        val vm = newForm()

        vm.dateChosen(LocalDate.of(2026, 12, 20))
        assertEquals(Instant.parse("2026-12-20T10:30:00Z"), vm.state.value.date)

        vm.timeChosen(8, 15)
        assertEquals(Instant.parse("2026-12-20T08:15:00Z"), vm.state.value.date)
    }

    @Test
    fun futureDateIsRejected() = runTest(dispatcher) {
        val vm = newForm()
        vm.fillRequired()
        vm.timeChosen(11, 0)

        vm.save("", "")
        advanceUntilIdle()

        assertEquals(setOf(VisitField.DATE), vm.state.value.errors.keys)
        assertTrue(visits.saves.isEmpty())
    }

    // ---- Validar ----

    @Test
    fun requiredFieldsShowTheirErrors() = runTest(dispatcher) {
        val vm = newForm()

        vm.save("", "")
        advanceUntilIdle()

        assertEquals(
            setOf(VisitField.APIARY, VisitField.HIVE, VisitField.BROOD, VisitField.TEMPERAMENT),
            vm.state.value.errors.keys,
        )
        assertTrue(visits.saves.isEmpty())
    }

    @Test
    fun longTextsAreRejected() = runTest(dispatcher) {
        val vm = newForm()
        vm.fillRequired()

        vm.save("a".repeat(201), "a".repeat(501))
        advanceUntilIdle()

        assertEquals(setOf(VisitField.TREATMENT, VisitField.NOTES), vm.state.value.errors.keys)
    }

    @Test
    fun choosingClearsTheErrorOfThatField() = runTest(dispatcher) {
        val vm = newForm()
        vm.save("", "")
        advanceUntilIdle()

        vm.selectBrood(BroodLevel.MEDIA)
        vm.selectApiary(FilterOption(3, "Apiário 3"))

        assertEquals(setOf(VisitField.TEMPERAMENT), vm.state.value.errors.keys)
    }

    // ---- Gravar ----

    @Test
    fun savesTheVisitAndCloses() = runTest(dispatcher) {
        val vm = newForm()
        vm.fillRequired()
        vm.queenSeenChanged(true)

        vm.save("  ", " Quadros cheios ")
        advanceUntilIdle()

        val expected = VisitInput(
            hiveId = 2,
            hiveName = "Colmeia 2",
            date = Instant.parse("2026-12-21T10:30:00Z"),
            queenSeen = true,
            broodLevel = BroodLevel.FORTE,
            temperament = Temperament.CALMA,
            treatment = null,
            notes = "Quadros cheios",
            location = null,
            photos = emptyList(),
        )
        assertEquals(listOf(null to expected), visits.saves)
        assertEquals(VisitFormDone(R.string.visit_form_sent), vm.state.value.done)
    }

    @Test
    fun withoutConnectionClosesSayingItStaysOnThePhone() = runTest(dispatcher) {
        visits.saveResult = SaveResult.Pending(5, ApiError.NoConnection)
        val vm = newForm()
        vm.fillRequired()

        vm.save("", "")
        advanceUntilIdle()

        assertEquals(VisitFormDone(R.string.visit_form_pending), vm.state.value.done)
    }

    @Test
    fun apiValidationKeepsTheFormOpenAndSavingAgainUpdatesTheSameVisit() = runTest(dispatcher) {
        visits.saveResult = SaveResult.Rejected(5, ApiError.Validation(mapOf("notes" to listOf("Demasiado longas."))))
        val vm = newForm()
        vm.fillRequired()

        vm.save("", "Notas")
        advanceUntilIdle()

        assertNull(vm.state.value.done)
        assertEquals(UiText.Literal("Demasiado longas."), vm.state.value.errors[VisitField.NOTES])
        assertEquals(UiText.Resource(R.string.error_validation), vm.state.value.message)

        visits.saveResult = null
        vm.save("", "Curtas")
        advanceUntilIdle()

        assertEquals(5L, visits.saves.last().first)
        assertEquals(VisitFormDone(R.string.visit_form_sent), vm.state.value.done)
    }

    @Test
    fun visitRefusedByTheApiIsRememberedUntilItIsAccepted() = runTest(dispatcher) {
        visits.saveResult = SaveResult.Rejected(5, ApiError.Validation(mapOf("notes" to listOf("Demasiado longas."))))
        val vm = newForm()
        vm.fillRequired()
        assertFalse(vm.wasRejected)

        vm.save("", "Notas")
        advanceUntilIdle()

        // Já está gravada, por isso não há alterações, mas ao sair é preciso avisar do erro.
        assertFalse(vm.hasChanges("", "Notas"))
        assertTrue(vm.wasRejected)

        visits.saveResult = null
        vm.save("", "Curtas")
        advanceUntilIdle()

        assertFalse(vm.wasRejected)
    }

    @Test
    fun otherRejectionClosesSayingItWasNotAccepted() = runTest(dispatcher) {
        // Por exemplo, a colmeia foi apagada noutro telemóvel.
        visits.saveResult = SaveResult.Rejected(5, ApiError.NotFound)
        val vm = newForm()
        vm.fillRequired()

        vm.save("", "")
        advanceUntilIdle()

        assertEquals(VisitFormDone(R.string.visit_form_rejected), vm.state.value.done)
    }

    // ---- Editar ----

    @Test
    fun editLoadsTheVisit() = runTest(dispatcher) {
        visits.visits.value = listOf(visit(id = 7, hive = 1, notes = "Antes"))

        val state = editForm().state.value

        assertTrue(state.isEditing)
        assertEquals(FilterOption(1, "Apiário 1"), state.apiary)
        assertEquals(FilterOption(1, "Colmeia 1"), state.hive)
        assertEquals(Instant.parse("2026-12-14T10:00:00Z"), state.date)
        assertTrue(state.queenSeen)
        assertEquals(BroodLevel.FORTE, state.broodLevel)
        assertEquals(Temperament.CALMA, state.temperament)
        assertEquals(VisitFill(treatment = "", notes = "Antes"), state.fill)
    }

    @Test
    fun fieldsAreFilledOnlyOnce() = runTest(dispatcher) {
        visits.visits.value = listOf(visit(id = 7))
        val vm = editForm()

        vm.fillDone()

        assertNull(vm.state.value.fill)
    }

    @Test
    fun editingAVisitThatIsGoneSaysSo() = runTest(dispatcher) {
        assertTrue(editForm(localId = 9).state.value.notFound)
    }

    @Test
    fun editingSavesTheSameVisit() = runTest(dispatcher) {
        visits.visits.value = listOf(visit(id = 7, hive = 1))
        val vm = editForm()

        vm.save("Ácido oxálico", "")
        advanceUntilIdle()

        val (localId, input) = visits.saves.single()
        assertEquals(7L, localId)
        assertEquals(1, input.hiveId)
        assertEquals("Ácido oxálico", input.treatment)
    }

    // ---- Alterações por gravar ----

    @Test
    fun newVisitHasChangesOnlyAfterSomethingIsChosenOrWritten() = runTest(dispatcher) {
        val vm = newForm(hiveId = 3)

        assertFalse(vm.hasChanges("", ""))
        assertTrue(vm.hasChanges("", "Nota"))

        vm.selectBrood(BroodLevel.FRACA)
        assertTrue(vm.hasChanges("", ""))
    }

    @Test
    fun editedVisitHasChangesWhenItDiffersFromWhatWasLoaded() = runTest(dispatcher) {
        visits.visits.value = listOf(visit(id = 7, notes = "Antes"))
        val vm = editForm()

        assertFalse(vm.hasChanges("", "Antes"))
        assertTrue(vm.hasChanges("", "Depois"))

        vm.queenSeenChanged(false)
        assertTrue(vm.hasChanges("", "Antes"))
    }

    // ---- Apiário mais próximo ----

    /** O GPS diz que o telemóvel está em [latitude], na longitude dos apiários. */
    private fun at(latitude: Double, accuracy: Float? = 8f) {
        location.outcome = LocationOutcome.Found(GpsFix(latitude, -8.4, accuracy))
    }

    private val VisitFormViewModel.found get() = state.value.place as VisitPlace.Found

    @Test
    fun atAnApiaryItComesChosenAndTheHiveIsLeftToTheUser() = runTest(dispatcher) {
        at(39.6101) // 11 m a norte do apiário 2

        val vm = newForm()

        assertEquals(FilterOption(2, "Apiário 2"), vm.state.value.apiary)
        assertEquals(listOf(3, 4), vm.state.value.hives.map { it.id })
        assertNull(vm.state.value.hive)
        assertEquals("Apiário 2", vm.found.name)
        assertEquals(11.1, vm.found.meters, 0.1)
        assertTrue(vm.found.isHere)
        assertFalse(vm.hasChanges("", ""))
    }

    @Test
    fun farFromEveryApiaryNoneIsChosen() = runTest(dispatcher) {
        at(39.6015) // 167 m a norte do apiário 1

        val vm = newForm()

        assertNull(vm.state.value.apiary)
        assertEquals("Apiário 1", vm.found.name)
        assertFalse(vm.found.isHere)
    }

    @Test
    fun hiveChosenByTheGpsIsNotAnUnsavedChange() = runTest(dispatcher) {
        at(39.62) // o apiário 3 só tem uma colmeia

        val vm = newForm()

        assertEquals(FilterOption(5, "Colmeia 5"), vm.state.value.hive)
        assertFalse(vm.hasChanges("", ""))
    }

    @Test
    fun openedFromAHiveKeepsItWhereverTheUserIs() = runTest(dispatcher) {
        at(39.61)

        val vm = newForm(hiveId = 1)

        assertEquals(FilterOption(1, "Apiário 1"), vm.state.value.apiary)
        assertEquals(FilterOption(1, "Colmeia 1"), vm.state.value.hive)
        assertEquals("Apiário 2", vm.found.name)
    }

    @Test
    fun gpsAnsweringLateDoesNotReplaceTheChoiceOfTheUser() = runTest(dispatcher) {
        at(39.61)
        location.waitFor = CompletableDeferred()
        val vm = newForm()
        assertEquals(VisitPlace.Locating, vm.state.value.place)
        vm.selectApiary(FilterOption(1, "Apiário 1"))

        location.waitFor!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(FilterOption(1, "Apiário 1"), vm.state.value.apiary)
        assertEquals("Apiário 2", vm.found.name)
    }

    @Test
    fun askingForTheLocationReplacesTheChoice() = runTest(dispatcher) {
        val vm = newForm()
        assertEquals(VisitPlace.NoPermission, vm.state.value.place)
        vm.selectApiary(FilterOption(1, "Apiário 1"))
        vm.selectHive(FilterOption(1, "Colmeia 1"))

        at(39.61)
        vm.locate()
        advanceUntilIdle()

        assertEquals(FilterOption(2, "Apiário 2"), vm.state.value.apiary)
        assertNull(vm.state.value.hive)
    }

    @Test
    fun choosingAnotherApiaryAfterTheGpsIsKeptWhenTheListsChange() = runTest(dispatcher) {
        at(39.61)
        val vm = newForm()
        vm.selectApiary(FilterOption(1, "Apiário 1"))

        hives.cachedHives.value += hive(6, apiary = 2)
        apiaries.cachedApiaries.value = apiaries.cachedApiaries.value.reversed()
        advanceUntilIdle()

        assertEquals(FilterOption(1, "Apiário 1"), vm.state.value.apiary)
    }

    @Test
    fun apiaryWithoutHivesDoesNotCount() = runTest(dispatcher) {
        apiaries.cachedApiaries.value += apiary(4, hives = 0).copy(latitude = 39.6103)
        at(39.6103) // em cima do apiário 4, a 33 m do 2

        val vm = newForm()

        assertEquals(FilterOption(2, "Apiário 2"), vm.state.value.apiary)
        assertEquals("Apiário 2", vm.found.name)
    }

    @Test
    fun withoutSavedListsTheApiaryIsChosenWhenTheyArrive() = runTest(dispatcher) {
        val saved = apiaries.cachedApiaries.value
        apiaries.cachedApiaries.value = emptyList()
        apiaries.list = ApiResult.Failure(ApiError.NoConnection)
        at(39.61)
        val vm = newForm()
        assertEquals(1, apiaries.calls)
        assertNull(vm.state.value.place)

        apiaries.cachedApiaries.value = saved
        advanceUntilIdle()

        assertEquals(FilterOption(2, "Apiário 2"), vm.state.value.apiary)
    }

    @Test
    fun impreciseLocationIsNotTrusted() = runTest(dispatcher) {
        at(39.61, accuracy = 2000f)
        val vm = newForm()
        assertNull(vm.state.value.apiary)
        assertEquals(VisitPlace.Imprecise(2000), vm.state.value.place)

        at(39.61, accuracy = null)
        vm.locate()
        advanceUntilIdle()
        assertEquals(VisitPlace.Imprecise(null), vm.state.value.place)

        vm.fillRequired()
        vm.save("", "")
        advanceUntilIdle()
        assertNull(visits.saves.single().second.location)
    }

    @Test
    fun eachGpsProblemHasItsMessage() = runTest(dispatcher) {
        val vm = newForm()
        vm.locationDenied()
        assertEquals(VisitPlace.Failed(R.string.visit_form_gps_denied), vm.state.value.place)

        location.outcome = LocationOutcome.LocationOff
        vm.locate()
        advanceUntilIdle()
        assertEquals(VisitPlace.Failed(R.string.visit_form_gps_off), vm.state.value.place)

        location.outcome = LocationOutcome.Unavailable
        vm.locate()
        advanceUntilIdle()
        assertEquals(VisitPlace.Failed(R.string.visit_form_gps_unavailable), vm.state.value.place)
    }

    @Test
    fun locationIsSavedWhenTheUserIsAtTheChosenApiary() = runTest(dispatcher) {
        at(39.6001) // 11 m a norte do apiário 1
        val vm = newForm()
        vm.fillRequired()

        vm.save("", "")
        advanceUntilIdle()

        assertEquals(GeoPoint(39.6001, -8.4), visits.saves.single().second.location)
    }

    @Test
    fun locationIsNotSavedFarFromTheChosenApiary() = runTest(dispatcher) {
        at(39.6015) // 167 m a norte do apiário 1
        val vm = newForm()
        vm.fillRequired()

        vm.save("", "")
        advanceUntilIdle()

        assertNull(visits.saves.single().second.location)
    }

    @Test
    fun locationIsNotSavedAtAnotherApiary() = runTest(dispatcher) {
        at(39.6101) // está no apiário 2, mas a visita é do 1
        val vm = newForm()
        vm.fillRequired()

        vm.save("", "")
        advanceUntilIdle()

        assertNull(visits.saves.single().second.location)
    }

    @Test
    fun locationCanBeAskedUnlessTheApiaryOfTheUserIsChosen() = runTest(dispatcher) {
        at(39.6101)
        val vm = newForm()
        assertFalse(vm.state.value.canLocate)

        vm.selectApiary(FilterOption(1, "Apiário 1"))
        assertTrue(vm.state.value.canLocate)

        vm.locate()
        advanceUntilIdle()
        assertEquals(FilterOption(2, "Apiário 2"), vm.state.value.apiary)
        assertFalse(vm.state.value.canLocate)
    }

    @Test
    fun visitCanBeSavedBeforeTheGpsAnswers() = runTest(dispatcher) {
        location.waitFor = CompletableDeferred()
        val vm = newForm()
        vm.fillRequired()

        vm.save("", "")
        advanceUntilIdle()

        assertNull(visits.saves.single().second.location)
        assertEquals(VisitFormDone(R.string.visit_form_sent), vm.state.value.done)
    }

    @Test
    fun editingDoesNotUseTheGps() = runTest(dispatcher) {
        visits.visits.value = listOf(visit(id = 7))
        at(39.61)

        val vm = editForm()

        assertEquals(0, location.calls)
        assertNull(vm.state.value.place)
    }

    @Test
    fun locationSurvivesTheAppBeingKilled() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        at(39.6101)
        val before = newForm(saved = saved)
        before.selectApiary(FilterOption(1, "Apiário 1"))
        advanceUntilIdle()

        val after = newForm(saved = saved)
        advanceUntilIdle()

        // Não volta a pedir a posição nem a trocar o apiário escolhido.
        assertEquals(1, location.calls)
        assertEquals(FilterOption(1, "Apiário 1"), after.state.value.apiary)
        assertEquals("Apiário 2", after.found.name)
    }

    // ---- Fotografias ----

    /** Tira uma fotografia, como a app da câmara: escreve no ficheiro que o formulário lhe dá. */
    private fun TestScope.takePhoto(vm: VisitFormViewModel, content: String = "foto") {
        vm.newPhoto()!!.writeText(content)
        vm.photoTaken(true)
        advanceUntilIdle()
    }

    @Test
    fun takenPhotoIsAddedAndSavedWithTheVisit() = runTest(dispatcher) {
        val vm = newForm()
        vm.fillRequired()

        takePhoto(vm)

        val photo = vm.state.value.photos.single()
        assertNull(photo.id)
        assertEquals("foto", File(photo.filePath!!).readText())
        assertTrue(vm.hasChanges("", ""))

        vm.save("", "")
        advanceUntilIdle()
        assertEquals(listOf(photo), visits.saves.single().second.photos)
    }

    @Test
    fun cancellingTheCameraAddsNothing() = runTest(dispatcher) {
        val vm = newForm()

        vm.newPhoto()
        vm.photoTaken(false)
        advanceUntilIdle()

        assertTrue(vm.state.value.photos.isEmpty())
        assertTrue(vm.state.value.errors.isEmpty())
    }

    @Test
    fun unreadablePhotoShowsAnErrorThatGoesAwayWithTheNextOne() = runTest(dispatcher) {
        val vm = newForm()

        takePhoto(vm, content = "")
        assertEquals(UiText.Resource(R.string.visit_form_photo_failed), vm.state.value.errors[VisitField.PHOTOS])
        assertFalse(vm.state.value.isAddingPhoto)

        takePhoto(vm)
        assertTrue(vm.state.value.errors.isEmpty())
        assertEquals(1, vm.state.value.photos.size)
    }

    @Test
    fun noMoreThanFivePhotos() = runTest(dispatcher) {
        val vm = newForm()
        repeat(5) { takePhoto(vm) }

        assertFalse(vm.state.value.canAddPhoto)
        assertNull(vm.newPhoto())

        vm.removePhoto(vm.state.value.photos.first())
        assertTrue(vm.state.value.canAddPhoto)
    }

    @Test
    fun removingANewPhotoDeletesItsFile() = runTest(dispatcher) {
        val vm = newForm()
        takePhoto(vm)
        val photo = vm.state.value.photos.single()

        vm.removePhoto(photo)

        assertTrue(vm.state.value.photos.isEmpty())
        assertFalse(File(photo.filePath!!).exists())
    }

    @Test
    fun removingASavedPhotoOnlyCountsAfterSaving() = runTest(dispatcher) {
        val file = folder.newFile("gravada.jpg")
        val (first, second) = listOf(VisitPhoto(1, file.path, 31), VisitPhoto(2, null, 32))
        visits.visits.value = listOf(visit(id = 7, photos = listOf(first, second)))
        val vm = editForm()
        assertEquals(listOf(first, second), vm.state.value.photos)

        vm.removePhoto(first)

        // Pode ainda sair sem gravar, e a fotografia tem de lá continuar.
        assertTrue(file.exists())
        assertTrue(vm.hasChanges("", ""))

        vm.save("", "")
        advanceUntilIdle()
        assertEquals(listOf(second), visits.saves.single().second.photos)
    }

    @Test
    fun savingAgainAfterARefusalDoesNotRepeatThePhotos() = runTest(dispatcher) {
        visits.saveResult = SaveResult.Rejected(5, ApiError.Validation(mapOf("photo" to listOf("Tem de ser JPEG."))))
        val vm = newForm()
        vm.fillRequired()
        takePhoto(vm)
        // O que fica gravado no telemóvel: a mesma fotografia, já com id.
        val saved = VisitPhoto(12, "gravada.jpg", null)
        visits.visits.value = listOf(visit(id = null, localId = 5, photos = listOf(saved)))

        vm.save("", "")
        advanceUntilIdle()

        assertEquals(UiText.Literal("Tem de ser JPEG."), vm.state.value.errors[VisitField.PHOTOS])
        assertEquals(listOf(saved), vm.state.value.photos)
        assertFalse(vm.hasChanges("", ""))
    }

    // ---- O Android fecha a app com a câmara aberta ----

    @Test
    fun formComesBackAsItWasAfterTheAppIsKilledWithTheCameraOpen() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val before = newForm(saved = saved)
        before.fillRequired()
        before.queenSeenChanged(true)
        before.dateChosen(LocalDate.of(2026, 12, 20))
        takePhoto(before, "primeira")
        before.newPhoto()!!.writeText("segunda")
        advanceUntilIdle()

        val after = newForm(saved = saved)
        after.photoTaken(true)
        advanceUntilIdle()

        val state = after.state.value
        assertEquals(FilterOption(1, "Apiário 1"), state.apiary)
        assertEquals(FilterOption(2, "Colmeia 2"), state.hive)
        assertEquals(listOf(1, 2), state.hives.map { it.id })
        assertEquals(Instant.parse("2026-12-20T10:30:00Z"), state.date)
        assertTrue(state.queenSeen)
        assertEquals(BroodLevel.FORTE, state.broodLevel)
        assertEquals(Temperament.CALMA, state.temperament)
        assertEquals(listOf("primeira", "segunda"), state.photos.map { File(it.filePath!!).readText() })
    }

    @Test
    fun editedVisitIsNotReadAgainAfterTheAppIsKilled() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        visits.visits.value = listOf(visit(id = 7, notes = "Antes"))
        editForm(saved = saved).selectBrood(BroodLevel.FRACA)
        advanceUntilIdle()

        val after = editForm(saved = saved)

        assertEquals(BroodLevel.FRACA, after.state.value.broodLevel)
        // Os textos já se guardam sozinhos nos campos: escrevê-los outra vez apagava o que lá estava.
        assertNull(after.state.value.fill)
        assertTrue(after.hasChanges("", "Antes"))
    }

    @Test
    fun newFormDeletesPhotosOfAnAbandonedOne() = runTest(dispatcher) {
        val abandoned = photos.newDraft().apply { writeText("foto") }

        newForm()

        assertFalse(abandoned.exists())
    }
}
