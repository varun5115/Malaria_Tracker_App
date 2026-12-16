package com.varun.malariatracker

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.varun.malariatracker.ui.theme.MalariaTrackerTheme

/** Worker proforma screens in page order; used to rebuild the back stack when a worker resumes. */
private val WORKER_ROUTES = listOf("demographics", "medical", "travel")

private fun roleToRoute(role: String): String = when (role) {
    "Clinician" -> "clinician"
    "Pathology" -> "pathology"
    "Health Worker" -> "health_worker"
    "Research Lab" -> "research_lab"
    "Contractor" -> "contractor"
    else -> "login"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val firstOpen = Lang.isUnset(this)
        Lang.init(this)
        // First open: ask for location through the normal Android popup (NIMR #3).
        // Screens that need the location ask again, or point to Settings, if it was refused.
        if (firstOpen && savedInstanceState == null && !hasLocationPermission(this)) {
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}.launch(LOCATION_PERMISSIONS)
        }
        setContent {
            MalariaTrackerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val context = LocalContext.current
                    val focusManager = LocalFocusManager.current
                    val nav = rememberNavController()
                    val currentRoute = nav.currentBackStackEntryAsState().value?.destination?.route

                    var currentPhone by rememberSaveable { mutableStateOf("") } // blank for a contractor's labourer
                    var currentPatientId by rememberSaveable { mutableStateOf("") } // blank until registered
                    var currentPatientName by rememberSaveable { mutableStateOf("") }

                    // Professional session (pre-fill + draft key).
                    var proPhone by rememberSaveable { mutableStateOf("") }
                    var proName by rememberSaveable { mutableStateOf("") }
                    var proHealthCentre by rememberSaveable { mutableStateOf("") }
                    // Set while a contractor is signed in; the worker screens then act for their labourers.
                    var contractorId by rememberSaveable { mutableStateOf("") }

                    fun workerDraftFor(phone: String, patientId: String) = when {
                        phone.isNotBlank() -> "worker:$phone"
                        patientId.isNotBlank() -> "worker:$patientId"
                        else -> "worker:new:$contractorId" // a contractor's labourer before registration
                    }
                    val workerDraft = workerDraftFor(currentPhone, currentPatientId)

                    fun toLogin() {
                        currentPhone = ""
                        currentPatientId = ""
                        currentPatientName = ""
                        proPhone = ""
                        proName = ""
                        proHealthCentre = ""
                        contractorId = ""
                        nav.navigate("login") { popUpTo(nav.graph.id) { inclusive = true } }
                    }

                    // Moves forward in the worker proforma and remembers how far the worker has got.
                    fun goWorker(route: String) {
                        Drafts.put(context, workerDraft, "route", route)
                        nav.navigate(route)
                    }

                    // Opens a registered worker: the dashboard once complete, otherwise the
                    // proforma where they left off, with every earlier page on the back stack.
                    fun openWorker(worker: CsvHelper.WorkerRecord) {
                        currentPhone = worker.phone
                        currentPatientId = worker.patientId
                        currentPatientName = worker.name
                        if (worker.status == CsvHelper.STATUS_COMPLETE) {
                            nav.navigate("home")
                        } else {
                            val last = Drafts.get(context, workerDraftFor(worker.phone, worker.patientId), "route") ?: "demographics"
                            // Routes since removed from the proforma (Section V, Symptoms) resume at the last page.
                            val upTo = WORKER_ROUTES.indexOf(last).let { if (it < 0) WORKER_ROUTES.lastIndex else it }
                            WORKER_ROUTES.take(upTo + 1).forEach { nav.navigate(it) }
                        }
                    }

                    // End of the proforma: write every section, mark the worker complete, drop the draft.
                    fun completeProfile() {
                        listOf(
                            "Demographics" to CsvHelper.DEMOGRAPHICS_HEADER,
                            "MedicalHistory" to CsvHelper.MEDICAL_HEADER,
                            "TravelHistory" to CsvHelper.TRAVEL_HEADER
                        ).forEach { (file, header) ->
                            Drafts.get(context, workerDraft, "row:$file")?.let {
                                CsvHelper.upsertRow(context, file, header, currentPatientId, it)
                            }
                        }
                        CsvHelper.upsertWorker(context, currentPatientId, currentPhone, CsvHelper.STATUS_COMPLETE, contractorId, currentPatientName)
                        Drafts.clear(context, workerDraft)
                        Toast.makeText(context, t("Profile complete!"), Toast.LENGTH_LONG).show()
                    }

                    // safeDrawingPadding keeps content clear of the status bar and the keyboard.
                    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        if (currentRoute != null && currentRoute != "login" && nav.previousBackStackEntry != null) {
                            val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                            TextButton(
                                onClick = { dispatcher?.onBackPressed() },
                                modifier = Modifier.padding(start = 4.dp)
                            ) {
                                Text("← " + t("Back"))
                            }
                        }

                        NavHost(
                            navController = nav,
                            startDestination = if (firstOpen) "language" else "login",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                // Tapping outside a field closes the keyboard.
                                .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
                        ) {
                            composable("language") {
                                LanguageScreen {
                                    // First open continues to login; otherwise return to where the 🌐 button was.
                                    if (nav.previousBackStackEntry == null) {
                                        nav.navigate("login") { popUpTo("language") { inclusive = true } }
                                    } else {
                                        nav.popBackStack()
                                    }
                                }
                            }
                            composable("login") {
                                LoginScreen(
                                    onLanguage = { nav.navigate("language") },
                                    onNewWorker = { phone ->
                                        currentPhone = phone
                                        currentPatientId = ""
                                        currentPatientName = ""
                                        nav.navigate("demographics")
                                    },
                                    onReturningWorker = { _, worker -> openWorker(worker) },
                                    onProfessionalLogin = { role, phone ->
                                        val info = CsvHelper.professionalInfo(context, phone, role)
                                        proPhone = phone
                                        proName = info?.name ?: ""
                                        proHealthCentre = info?.healthCentre ?: ""
                                        if (role == "Contractor") {
                                            contractorId = info?.proId ?: ""
                                            nav.navigate("contractor_home")
                                        } else {
                                            nav.navigate(roleToRoute(role))
                                        }
                                    },
                                    onRegisterProfessional = { nav.navigate("pro_registration") }
                                )
                            }
                            composable("pro_registration") {
                                ProfessionalRegistrationScreen(onDone = { toLogin() })
                            }
                            composable("demographics") {
                                DemographicsScreen(
                                    draftKey = workerDraft,
                                    phone = currentPhone,
                                    patientId = currentPatientId,
                                    contractorId = contractorId,
                                    onRegistered = { id, name ->
                                        // A labourer's draft was kept under a temporary key until the ID existed.
                                        if (contractorId.isNotBlank()) Drafts.move(context, workerDraft, "worker:$id")
                                        currentPatientId = id
                                        currentPatientName = name
                                    },
                                    onNavigateNext = { name ->
                                        currentPatientName = name
                                        goWorker("medical")
                                    },
                                    onCancel = {
                                        Drafts.clear(context, workerDraft)
                                        if (contractorId.isNotBlank()) nav.popBackStack() else toLogin()
                                    }
                                )
                            }
                            composable("medical") {
                                MedicalHistoryScreen(workerDraft, currentPatientId, currentPatientName) { goWorker("travel") }
                            }
                            composable("travel") {
                                TravelHistoryScreen(workerDraft, currentPatientId, currentPatientName) {
                                    completeProfile()
                                    if (contractorId.isNotBlank()) {
                                        nav.popBackStack("contractor_home", inclusive = false)
                                    } else {
                                        nav.navigate("home") { popUpTo("login") }
                                    }
                                }
                            }
                            composable("home") {
                                HomeScreen(currentPatientId, currentPatientName, onLanguage = { nav.navigate("language") }) { nav.navigate(it) }
                            }
                            composable("exit") { MovementScreen(exit = true, patientId = currentPatientId) { nav.popBackStack() } }
                            composable("entry") { MovementScreen(exit = false, patientId = currentPatientId) { nav.popBackStack() } }
                            composable("unwell") { UnwellScreen(currentPatientId) { nav.popBackStack() } }
                            composable("family") { PeopleScreen(family = true, patientId = currentPatientId) }
                            composable("roommate") { PeopleScreen(family = false, patientId = currentPatientId) }
                            composable("transfer") { TransferSiteScreen(currentPatientId) { nav.popBackStack() } }
                            composable("contractor_home") {
                                ContractorHomeScreen(
                                    contractorId = contractorId,
                                    contractorName = proName,
                                    onQuestionnaire = { nav.navigate("contractor") },
                                    onRegisterLabourer = {
                                        currentPhone = ""
                                        currentPatientId = ""
                                        currentPatientName = ""
                                        nav.navigate("demographics")
                                    },
                                    onOpenLabourer = { openWorker(it) }
                                )
                            }
                            composable("clinician") {
                                ClinicianScreen(draftKey = "pro:$proPhone:Clinician", initialName = proName, initialHealthCentre = proHealthCentre, onFinish = { toLogin() })
                            }
                            composable("pathology") {
                                PathologyScreen(draftKey = "pro:$proPhone:Pathology", initialName = proName, initialHealthCentre = proHealthCentre, onFinish = { toLogin() })
                            }
                            composable("health_worker") {
                                HealthWorkerScreen(draftKey = "pro:$proPhone:Health Worker", initialName = proName, initialHealthCentre = proHealthCentre, onFinish = { toLogin() })
                            }
                            composable("research_lab") {
                                ResearchLabScreen(draftKey = "pro:$proPhone:Research Lab", initialName = proName, onFinish = { toLogin() })
                            }
                            composable("contractor") {
                                ContractorScreen(draftKey = "pro:$proPhone:Contractor", initialName = proName, onFinish = { nav.popBackStack() })
                            }
                        }
                    }
                }
            }
        }
    }
}
