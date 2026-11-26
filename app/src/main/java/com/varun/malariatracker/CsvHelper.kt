package com.varun.malariatracker // Ensure this matches your package name

import android.os.Environment
import java.io.File
import java.io.FileWriter
import android.content.Context

object CsvHelper {

    // Headers for the worker proforma files. The first column is always the Patient ID.
    const val DEMOGRAPHICS_HEADER = "ID,NimrID,ConstructionSite,PhcUhcName,PhcUhcAddress,GeoLocation,Name,DOB,Age,Gender,Mobile,AltMobile,GovIDType,GovIDNumber,PresentAddr,PermAddr,Language"
    const val MEDICAL_HEADER = "ID,DiagnosedMalaria,TimesIn2Years,LastDetection,TreatmentPlaces,DiagnosisTestPerformed,SameDayReport,ReportMethods,MedicationPeriod,MedicineCourseCompleted,MobileBrand,Qualification,Repellent,MosquitoNet"
    const val TRAVEL_HEADER = "ID,StayDuration,HomeStayDuration,FeverBeforeComing"
    const val TRAVEL_PLAN_HEADER = "ID,PlanningToVisit,PlannedDeparture,PlannedReturn,PlannedPlaces,TravelledPast3Months,PastDeparture,PastReturn,PastPlaces,FeverOrMalaria,TreatmentGiven,FullCourseCompleted,PlaceOfTreatment"
    const val SYMPTOMS_HEADER = "EntryID,Timestamp,PatientID,FeverToday,Temperature,FeverDuration,AssociatedSymptoms,IllnessDate,BreathingDifficulty,AbleForTesting"

    // All CSVs live in the app's external Downloads dir.
    private fun dir(context: Context): File? =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)

    // Helper function to write a row to a specific CSV file in the Downloads folder
    fun saveToCsv(context: Context, fileName: String, header: String, rowData: String) {
        try {
            val downloadsDir = dir(context)
            val file = File(downloadsDir, "$fileName.csv")

            // Check if we need to write the header row
            val isNewFile = !file.exists()

            val writer = FileWriter(file, true) // true = append to the end of the file
            if (isNewFile) {
                writer.append(header).append("\n")
            }
            writer.append(rowData).append("\n")
            writer.flush()
            writer.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun escapeCsv(value: String): String {
        return "\"" +
                value.replace("\"", "\"\"") +
                "\""
    }

    // Un-quotes a CSV field written by escapeCsv (strips wrapping quotes, un-doubles inner quotes).
    // Leaves plain unquoted fields untouched.
    private fun unescapeCsv(field: String): String {
        val raw = field.trim()
        return if (raw.length >= 2 && raw.startsWith("\"") && raw.endsWith("\""))
            raw.substring(1, raw.length - 1).replace("\"\"", "\"")
        else raw
    }

    // Returns the first CSV column of a line, tolerant of quoting.
    private fun firstField(line: String): String = unescapeCsv(line.substringBefore(","))

    // Function to check if a Unique ID already exists in Demographics.csv.
    // NOTE: previously compared the raw (quoted) first column against the plain id,
    // so it never matched — that broke returning-user detection. Now quote-tolerant,
    // and skips the header row.
    fun doesIdExist(context: Context, id: String): Boolean {
        try {
            val file = File(dir(context), "Demographics.csv")
            if (!file.exists()) return false
            return file.readLines().drop(1).any { firstField(it) == id }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }

    /**
     * Replaces the row whose first column equals [key], or appends it if there is none.
     * Used for records that are written once and later completed or updated.
     */
    fun upsertRow(context: Context, fileName: String, header: String, key: String, rowData: String) {
        try {
            val file = File(dir(context), "$fileName.csv")
            val rows = if (file.exists()) file.readLines().drop(1).filter { it.isNotBlank() }.toMutableList() else mutableListOf()
            val i = rows.indexOfFirst { firstField(it) == key }
            if (i >= 0) rows[i] = rowData else rows += rowData
            file.writeText((listOf(header) + rows).joinToString("\n", postfix = "\n"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ---------------------------------------------------------------------------
    // Login index files. Key columns come FIRST and are written unescaped so a
    // simple split(",") lookup is safe even if a later Name/HealthCentre field
    // contains a comma.
    //
    //   Workers.csv        -> PatientID,Phone,Status,ContractorID,Name
    //                         (Phone is blank for labourers registered by a contractor)
    //   Professionals.csv  -> Phone,Role,ProID,Name,HealthCentre
    //                         (ProID is C0001, C0002, ... for contractors, blank otherwise)
    // ---------------------------------------------------------------------------

    /** Registered = first six questions saved; Complete = whole proforma saved. */
    const val STATUS_REGISTERED = "REGISTERED"
    const val STATUS_COMPLETE = "COMPLETE"

    private const val WORKERS_HEADER = "PatientID,Phone,Status,ContractorID,Name"
    private const val PROFESSIONALS_HEADER = "Phone,Role,ProID,Name,HealthCentre"

    data class WorkerRecord(
        val patientId: String,
        val phone: String,
        val status: String,
        val contractorId: String,
        val name: String
    )

    private fun workerRows(context: Context): List<WorkerRecord> {
        val f = File(dir(context), "Workers.csv")
        if (!f.exists()) return emptyList()
        return f.readLines().drop(1).filter { it.isNotBlank() }
            .map { it.split(",", limit = 5) }
            .map { WorkerRecord(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }, it.getOrElse(3) { "" }, unescapeCsv(it.getOrElse(4) { "" })) }
    }

    /** Sequential patient id: P0001, P0002, ... (padding is a minimum width, not a cap). */
    fun nextPatientId(context: Context): String {
        val count = workerRows(context).count { it.patientId.startsWith("P") }
        return "P" + (count + 1).toString().padStart(4, '0')
    }

    /** ID for a labourer registered by a contractor: C0001-RAMESHKUMAR-1. */
    fun nextLabourerId(context: Context, contractorId: String, name: String): String {
        val n = labourersOf(context, contractorId).size + 1
        return "$contractorId-${name.uppercase().filter { it in 'A'..'Z' }}-$n"
    }

    fun labourersOf(context: Context, contractorId: String): List<WorkerRecord> =
        workerRows(context).filter { it.contractorId == contractorId }

    /** The worker registered with this phone, or null if not registered. */
    fun findWorkerByPhone(context: Context, phone: String): WorkerRecord? =
        if (phone.isBlank()) null else workerRows(context).firstOrNull { it.phone == phone }

    fun findWorkerById(context: Context, id: String): WorkerRecord? =
        workerRows(context).firstOrNull { it.patientId.equals(id.trim(), ignoreCase = true) }

    /** Looks a worker up by Patient ID or by mobile number. */
    fun findWorker(context: Context, idOrPhone: String): WorkerRecord? =
        findWorkerById(context, idOrPhone) ?: findWorkerByPhone(context, idOrPhone.filter { !it.isWhitespace() })

    fun upsertWorker(context: Context, patientId: String, phone: String, status: String, contractorId: String, name: String) {
        upsertRow(context, "Workers", WORKERS_HEADER, patientId, "$patientId,$phone,$status,$contractorId,${escapeCsv(name)}")
    }

    // Credentials.csv -> Key,Password, where Key = "<phone>:<role>" and role is "Worker" or a
    // professional role. Passwords are plain text for now; proper hashing/OTP comes later.

    fun setPassword(context: Context, phone: String, role: String, password: String) {
        upsertRow(context, "Credentials", "Key,Password", "$phone:$role", "$phone:$role,$password")
    }

    fun checkPassword(context: Context, phone: String, role: String, password: String): Boolean {
        val f = File(dir(context), "Credentials.csv")
        if (!f.exists()) return false
        return f.readLines().drop(1)
            .map { it.split(",", limit = 2) }
            .any { it.getOrNull(0) == "$phone:$role" && it.getOrNull(1) == password }
    }

    private fun professionalRows(context: Context): List<List<String>> {
        val f = File(dir(context), "Professionals.csv")
        if (!f.exists()) return emptyList()
        return f.readLines().drop(1).filter { it.isNotBlank() }.map { it.split(",", limit = 4) }
    }

    /** All professional roles registered against this phone (empty if none). */
    fun findProfessionalRoles(context: Context, phone: String): List<String> =
        professionalRows(context).filter { it.getOrNull(0) == phone }.mapNotNull { it.getOrNull(1) }.distinct()

    data class ProfessionalInfo(val proId: String, val name: String, val healthCentre: String)

    fun professionalInfo(context: Context, phone: String, role: String): ProfessionalInfo? =
        professionalRows(context).firstOrNull { it.getOrNull(0) == phone && it.getOrNull(1) == role }?.let {
            val rest = parseCsvLine(it.getOrElse(3) { "" })
            ProfessionalInfo(it.getOrElse(2) { "" }, rest.getOrElse(0) { "" }, rest.getOrElse(1) { "" })
        }

    fun isProfessionalRegistered(context: Context, phone: String, role: String): Boolean =
        findProfessionalRoles(context, phone).contains(role)

    /** Saves the professional and returns their ProID (C#### for contractors, blank otherwise). */
    fun registerProfessional(context: Context, phone: String, role: String, name: String, healthCentre: String): String {
        val proId = if (role == "Contractor")
            "C" + (professionalRows(context).count { it.getOrNull(1) == "Contractor" } + 1).toString().padStart(4, '0')
        else ""
        saveToCsv(context, "Professionals", PROFESSIONALS_HEADER, "$phone,$role,$proId,${escapeCsv(name)},${escapeCsv(healthCentre)}")
        return proId
    }

    // ---------------------------------------------------------------------------
    // Dashboard files (one row per submission, PatientID in the third column).
    // ---------------------------------------------------------------------------
    const val MOVEMENTS_HEADER = "EntryID,Timestamp,PatientID,Type,Place,Date,Location"
    const val FAMILY_HEADER = "EntryID,Timestamp,PatientID,Name,Relationship,Age"
    const val ROOMMATES_HEADER = "EntryID,Timestamp,PatientID,Name,Age"
    const val UNWELL_HEADER = "EntryID,Timestamp,PatientID,WhoUnwell,Symptoms,Location"
    const val SITE_TRANSFERS_HEADER = "EntryID,Timestamp,PatientID,SiteName,Location"

    /** Splits one CSV line, honouring quoted fields. */
    fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { cur.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
    }

    /** Rows of [fileName] (parsed, header skipped) whose [column] equals [value]. */
    fun readRows(context: Context, fileName: String, column: Int, value: String): List<List<String>> {
        val f = File(dir(context), "$fileName.csv")
        if (!f.exists()) return emptyList()
        return f.readLines().drop(1).filter { it.isNotBlank() }.map { parseCsvLine(it) }.filter { it.getOrNull(column) == value }
    }

    /** Sets one column of the row whose first column is [key]; does nothing if there is no such row. */
    fun updateField(context: Context, fileName: String, key: String, column: Int, value: String) {
        val f = File(dir(context), "$fileName.csv")
        if (!f.exists()) return
        val lines = f.readLines().filter { it.isNotBlank() }
        val updated = lines.mapIndexed { i, line ->
            val fields = parseCsvLine(line)
            if (i == 0 || fields.firstOrNull() != key || column >= fields.size) line
            else fields.toMutableList().also { it[column] = value }.joinToString(",") { escapeCsv(it) }
        }
        f.writeText(updated.joinToString("\n", postfix = "\n"))
    }
}
