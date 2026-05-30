package com.coco.digitalclasstreasurer

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.Date
import androidx.core.widget.addTextChangedListener
import androidx.recyclerview.widget.RecyclerView
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Environment
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var layoutHome: View
    private lateinit var layoutTracking: View
    private lateinit var layoutReports: View
    private lateinit var layoutSettings: View
    private lateinit var layoutStudents: View
    private lateinit var bottomNavigation: BottomNavigationView
    private lateinit var db: AppDatabase

    private val allTransactions = mutableListOf<Transaction>()
    private lateinit var homeAdapter: TransactionAdapter
    private lateinit var trackingAdapter: TransactionAdapter
    private lateinit var studentAdapter: StudentAdapter
    private val allStudents = mutableListOf<Student>()

    private var currentFilter = "Semua"
    private var currentSearchQuery = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AppDatabase.getDatabase(this)

        // Initialize Views from included layouts
        layoutHome = findViewById(R.id.layoutHomeView)
        layoutTracking = findViewById(R.id.layoutTrackingView)
        layoutReports = findViewById(R.id.layoutReportsView)
        layoutSettings = findViewById(R.id.layoutSettingsView)
        layoutStudents = findViewById(R.id.layoutStudentsView)
        bottomNavigation = findViewById(R.id.bottomNavigation)

        setupHomeUI()
        setupTrackingUI(layoutTracking)
        setupReportsUI()
        setupSettingsUI()
        setupStudentsUI()
        observeTransactions()
        observeStudents()

        // Setup FAB and Action Buttons for Dialog
        layoutHome.findViewById<View>(R.id.fabAdd).setOnClickListener {
            showAddTransactionDialog()
        }
        layoutHome.findViewById<View>(R.id.btnTambahPemasukan).setOnClickListener {
            showAddTransactionDialog(isIncomeDefault = true)
        }
        layoutHome.findViewById<View>(R.id.btnTambahPengeluaran).setOnClickListener {
            showAddTransactionDialog(isIncomeDefault = false)
        }

        bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> showHome()
                R.id.nav_tracking -> showTracking()
                R.id.nav_reports -> showReports()
                R.id.nav_settings -> showSettings()
            }
            true
        }
    }

    private fun updateTrackingList() {
        val filtered = allTransactions.filter { 
            val matchesQuery = it.title.lowercase().contains(currentSearchQuery.lowercase())
            val matchesFilter = when(currentFilter) {
                "Pemasukan" -> it.isIncome
                "Pengeluaran" -> !it.isIncome
                else -> true
            }
            matchesQuery && matchesFilter
        }
        trackingAdapter.updateData(filtered)
    }

    private fun showAddTransactionDialog(isIncomeDefault: Boolean = true) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_transaction, null)
        val dialog = AlertDialog.Builder(this, R.style.Theme_DigitalClassTreasurer)
            .setView(dialogView)
            .create()

        val toggleGroup = dialogView.findViewById<MaterialButtonToggleGroup>(R.id.toggleGroup)
        val etTitle = dialogView.findViewById<TextInputEditText>(R.id.etTitle)
        val etAmount = dialogView.findViewById<TextInputEditText>(R.id.etAmount)
        val etDate = dialogView.findViewById<TextInputEditText>(R.id.etDate)
        val btnSave = dialogView.findViewById<View>(R.id.btnSave)
        val btnCancel = dialogView.findViewById<View>(R.id.btnCancel)

        toggleGroup.check(if (isIncomeDefault) R.id.btnTypeIncome else R.id.btnTypeExpense)

        val datePicker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Pilih Tanggal")
            .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
            .build()

        etDate.setOnClickListener {
            datePicker.show(supportFragmentManager, "DATE_PICKER")
        }

        datePicker.addOnPositiveButtonClickListener { selection ->
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = selection
            val format = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
            etDate.setText(format.format(calendar.time))
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val title = etTitle.text.toString()
            val amountStr = etAmount.text.toString()
            val date = etDate.text.toString()
            val isIncome = toggleGroup.checkedButtonId == R.id.btnTypeIncome

            if (title.isNotEmpty() && amountStr.isNotEmpty() && date.isNotEmpty()) {
                val amount = amountStr.toLongOrNull() ?: 0L
                val newTransaction = Transaction(title = title, date = date, amount = amount, isIncome = isIncome)
                
                lifecycleScope.launch {
                    db.transactionDao().insertTransaction(newTransaction)
                    dialog.dismiss()
                    Toast.makeText(this@MainActivity, "Transaksi berhasil disimpan", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Harap isi semua data", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private fun showDeleteTransactionDialog(transaction: Transaction) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Transaksi")
            .setMessage("Apakah Anda yakin ingin menghapus transaksi '${transaction.title}'?")
            .setPositiveButton("Hapus") { _, _ ->
                lifecycleScope.launch {
                    db.transactionDao().deleteTransaction(transaction)
                    Toast.makeText(this@MainActivity, "Transaksi dihapus", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun setupTrackingUI(view: View) {
        val rvTracking = view.findViewById<RecyclerView>(R.id.rvTrackingTransactions)
        trackingAdapter = TransactionAdapter(mutableListOf()) { transaction ->
            showDeleteTransactionDialog(transaction)
        }
        rvTracking.layoutManager = LinearLayoutManager(this)
        rvTracking.adapter = trackingAdapter

        val filterAll = view.findViewById<TextView>(R.id.filterAll)
        val filterIncome = view.findViewById<TextView>(R.id.filterIncome)
        val filterExpense = view.findViewById<TextView>(R.id.filterExpense)
        val etSearch = view.findViewById<android.widget.EditText>(R.id.etSearch)

        // Setup Month & Year Spinners
        val spinnerMonth = view.findViewById<AutoCompleteTextView>(R.id.spinnerMonth)
        val spinnerYear = view.findViewById<AutoCompleteTextView>(R.id.spinnerYear)
        val btnDownloadPDF = view.findViewById<View>(R.id.btnDownloadPDF)

        val months = arrayOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", 
                            "Juli", "Agustus", "September", "Oktober", "November", "Desember")
        val years = (2020..2030).map { it.toString() }.toTypedArray()

        val monthAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, months)
        val yearAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, years)

        spinnerMonth.setAdapter(monthAdapter)
        spinnerYear.setAdapter(yearAdapter)

        val calendar = Calendar.getInstance()
        spinnerMonth.setText(months[calendar.get(Calendar.MONTH)], false)
        spinnerYear.setText(calendar.get(Calendar.YEAR).toString(), false)

        // Initial summary update
        updateTrackingSummary()

        spinnerMonth.setOnItemClickListener { _, _, _, _ -> updateTrackingSummary() }
        spinnerYear.setOnItemClickListener { _, _, _, _ -> updateTrackingSummary() }

        btnDownloadPDF.setOnClickListener {
            val selectedMonth = spinnerMonth.text.toString()
            val selectedYear = spinnerYear.text.toString()
            
            val monthShort = when(selectedMonth) {
                "Januari" -> "Jan"
                "Februari" -> "Feb"
                "Maret" -> "Mar"
                "April" -> "Apr"
                "Mei" -> "Mei"
                "Juni" -> "Jun"
                "Juli" -> "Jul"
                "Agustus" -> "Agu"
                "September" -> "Sep"
                "Oktober" -> "Okt"
                "November" -> "Nov"
                "Desember" -> "Des"
                else -> ""
            }

            val filtered = allTransactions.filter { it.date.contains(monthShort) && it.date.contains(selectedYear) }
            generateProfessionalPDF(
                title = "LAPORAN NERACA BULANAN",
                subtitle = "$selectedMonth $selectedYear",
                transactions = filtered,
                initialBalance = 0L // Can be linked to actual carry-over balance if needed
            )
        }

        val filters = listOf(filterAll, filterIncome, filterExpense)
        filters.forEach { filter ->
            filter.setOnClickListener {
                filters.forEach { 
                    it.setBackgroundResource(R.drawable.bg_filter_inactive)
                    it.setTextColor(getColor(R.color.text_grey))
                }
                filter.setBackgroundResource(R.drawable.bg_filter_active)
                filter.setTextColor(getColor(R.color.white))
                currentFilter = filter.text.toString()
                updateTrackingList()
            }
        }

        etSearch.addTextChangedListener {
            currentSearchQuery = it.toString()
            updateTrackingList()
        }
    }

    private fun generateMonthlyPDF(month: String, year: String) {
        val monthShort = when(month) {
            "Januari" -> "Jan"
            "Februari" -> "Feb"
            "Maret" -> "Mar"
            "April" -> "Apr"
            "Mei" -> "Mei"
            "Juni" -> "Jun"
            "Juli" -> "Jul"
            "Agustus" -> "Agu"
            "September" -> "Sep"
            "Oktober" -> "Okt"
            "November" -> "Nov"
            "Desember" -> "Des"
            else -> ""
        }

        val filteredData = allTransactions.filter { 
            it.date.contains(monthShort) && it.date.contains(year)
        }

        if (filteredData.isEmpty()) {
            Toast.makeText(this, "Tidak ada transaksi di bulan $month $year", Toast.LENGTH_SHORT).show()
            return
        }

        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        val paint = Paint()

        // Hitung total pemasukan dan pengeluaran
        val totalIncome = filteredData.filter { it.isIncome }.sumOf { it.amount }
        val totalExpense = filteredData.filter { !it.isIncome }.sumOf { it.amount }
        val balance = totalIncome - totalExpense

        // Judul Laporan
        paint.textSize = 20f
        paint.isFakeBoldText = true
        canvas.drawText("LAPORAN KEUANGAN KELAS", 50f, 50f, paint)
        
        paint.textSize = 14f
        paint.isFakeBoldText = false
        canvas.drawText("Periode: $month $year", 50f, 75f, paint)

        var yPos = 120f
        paint.textSize = 11f
        
        // Header Tabel
        paint.isFakeBoldText = true
        canvas.drawText("Tanggal", 50f, yPos, paint)
        canvas.drawText("Keterangan", 140f, yPos, paint)
        canvas.drawText("Tipe", 380f, yPos, paint)
        canvas.drawText("Jumlah", 480f, yPos, paint)
        
        yPos += 10f
        canvas.drawLine(50f, yPos, 550f, yPos, paint)
        yPos += 25f
        paint.isFakeBoldText = false

        // Isi Tabel
        for (transaction in filteredData) {
            canvas.drawText(transaction.date, 50f, yPos, paint)
            
            val title = if (transaction.title.length > 30) transaction.title.substring(0, 27) + "..." else transaction.title
            canvas.drawText(title, 140f, yPos, paint)
            
            canvas.drawText(if (transaction.isIncome) "Masuk" else "Keluar", 380f, yPos, paint)
            canvas.drawText("Rp ${transaction.amount}", 480f, yPos, paint)
            
            yPos += 25f
            if (yPos > 700) {
                canvas.drawText("... bersambung", 50f, yPos, paint)
                break 
            }
        }

        // Garis pemisah ringkasan
        yPos += 10f
        canvas.drawLine(50f, yPos, 550f, yPos, paint)
        yPos += 30f

        // Ringkasan
        paint.isFakeBoldText = true
        canvas.drawText("RINGKASAN:", 50f, yPos, paint)
        yPos += 25f
        
        paint.isFakeBoldText = false
        canvas.drawText("Total Pemasukan", 50f, yPos, paint)
        canvas.drawText(": Rp $totalIncome", 200f, yPos, paint)
        yPos += 20f
        
        canvas.drawText("Total Pengeluaran", 50f, yPos, paint)
        canvas.drawText(": Rp $totalExpense", 200f, yPos, paint)
        yPos += 30f
        
        paint.isFakeBoldText = true
        paint.textSize = 14f
        canvas.drawText("SALDO AKHIR", 50f, yPos, paint)
        canvas.drawText(": Rp $balance", 200f, yPos, paint)

        pdfDocument.finishPage(page)

        val fileName = "Laporan_${month}_${year}.pdf"
        val file = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), fileName)

        try {
            pdfDocument.writeTo(FileOutputStream(file))
            Toast.makeText(this, "PDF disimpan: Documents/$fileName", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Gagal menyimpan PDF", Toast.LENGTH_SHORT).show()
        } finally {
            pdfDocument.close()
        }
    }

    private fun setupHomeUI() {
        val rvTransactions = layoutHome.findViewById<RecyclerView>(R.id.rvTransactions)
        homeAdapter = TransactionAdapter(allTransactions) { transaction ->
            showDeleteTransactionDialog(transaction)
        }
        rvTransactions.layoutManager = LinearLayoutManager(this)
        rvTransactions.adapter = homeAdapter
    }

    private fun setupReportsUI() {
        val btnExport = layoutReports.findViewById<View>(R.id.btnExportAll)
        btnExport.setOnClickListener {
            Toast.makeText(this, "Mengekspor semua laporan ke CSV...", Toast.LENGTH_SHORT).show()
        }
        
        layoutReports.findViewById<View>(R.id.tvLihatSemuaBulanan).setOnClickListener {
            showTracking()
            bottomNavigation.selectedItemId = R.id.nav_tracking
        }

        updateReportsData()
    }

    private fun updateReportsData() {
        val calendar = Calendar.getInstance()

        // Update Total Saldo and Month Year Header
        val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale("id", "ID"))
        layoutReports.findViewById<TextView>(R.id.tvReportMonthYear).text = monthYearFormat.format(calendar.time)

        // Monthly Chart
        updateMonthlyChart()

        // List Bulanan
        updateMonthlyReportsList()

        // List Mingguan
        updateWeeklyReportsList()
        
        // Insight
        updateInsight()
    }

    private fun updateMonthlyChart() {
        val monthFormat = SimpleDateFormat("MMM", Locale("id", "ID"))
        
        // Get last 3 months
        val last3Months = mutableListOf<Pair<String, Int>>()
        for (i in 2 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.MONTH, -i)
            last3Months.add(Pair(monthFormat.format(cal.time), cal.get(Calendar.MONTH)))
        }

        val incomeViews = listOf(
            layoutReports.findViewById<View>(R.id.viewBar1Income),
            layoutReports.findViewById<View>(R.id.viewBar2Income),
            layoutReports.findViewById<View>(R.id.viewBar3Income)
        )
        val expenseViews = listOf(
            layoutReports.findViewById<View>(R.id.viewBar1Expense),
            layoutReports.findViewById<View>(R.id.viewBar2Expense),
            layoutReports.findViewById<View>(R.id.viewBar3Expense)
        )

        val maxAmount = allTransactions.groupBy { 
            val date = try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
            val cal = Calendar.getInstance()
            if (date != null) cal.time = date
            "${cal.get(Calendar.MONTH)}-${cal.get(Calendar.YEAR)}"
        }.map { entry ->
            val inc = entry.value.filter { it.isIncome }.sumOf { it.amount }
            val exp = entry.value.filter { !it.isIncome }.sumOf { it.amount }
            maxOf(inc, exp)
        }.maxOrNull() ?: 1L

        last3Months.forEachIndexed { index, (_, monthInt) ->
            val monthTransactions = allTransactions.filter {
                val date = try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
                val cal = Calendar.getInstance()
                if (date != null) cal.time = date
                cal.get(Calendar.MONTH) == monthInt
            }
            val income = monthTransactions.filter { it.isIncome }.sumOf { it.amount }
            val expense = monthTransactions.filter { !it.isIncome }.sumOf { it.amount }

            val incomeHeight = (income.toFloat() / maxAmount * 100).toInt().coerceAtLeast(10)
            val expenseHeight = (expense.toFloat() / maxAmount * 100).toInt().coerceAtLeast(10)

            incomeViews[index].layoutParams.height = dpToPx(incomeHeight)
            expenseViews[index].layoutParams.height = dpToPx(expenseHeight)
            incomeViews[index].requestLayout()
            expenseViews[index].requestLayout()
        }
    }

    private fun updateMonthlyReportsList() {
        val llMonthly = layoutReports.findViewById<LinearLayout>(R.id.llMonthlyReports)
        llMonthly.removeAllViews()

        val groupedData = allTransactions.groupBy {
            val date = try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
            val cal = Calendar.getInstance()
            if (date != null) cal.time = date
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.timeInMillis
        }.toSortedMap()

        var previousBalance = 0L

        val sortedMonths = groupedData.keys.toList()
        
        // We need to calculate cumulative balance
        val reportItems = mutableListOf<Triple<Long, String, List<Transaction>>>()
        
        sortedMonths.forEach { timeMillis ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = timeMillis
            val monthYear = SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(cal.time)
            val transactions = groupedData[timeMillis] ?: emptyList()
            
            val income = transactions.filter { it.isIncome }.sumOf { it.amount }
            val expense = transactions.filter { !it.isIncome }.sumOf { it.amount }
            val currentMonthNet = income - expense
            
            val displayPrevBalance = previousBalance
            val finalBalance = previousBalance + currentMonthNet
            
            reportItems.add(Triple(displayPrevBalance, monthYear, transactions))
            
            previousBalance = finalBalance
        }

        // Display in reverse order (newest first)
        reportItems.asReversed().forEach { (prevBal, monthYear, transactions) ->
            val itemView = LayoutInflater.from(this).inflate(R.layout.item_report_monthly, llMonthly, false)
            itemView.findViewById<TextView>(R.id.tvMonthYear).text = monthYear
            
            val income = transactions.filter { it.isIncome }.sumOf { it.amount }
            val expense = transactions.filter { !it.isIncome }.sumOf { it.amount }
            val finalBal = prevBal + (income - expense)

            itemView.findViewById<TextView>(R.id.tvIncome).text = "Pemasukan: Rp $income"
            itemView.findViewById<TextView>(R.id.tvPrevBalance).text = "Sisa Saldo Bulan Lalu: Rp $prevBal"
            itemView.findViewById<TextView>(R.id.tvTotalBalance).text = "Saldo Akhir: Rp $finalBal"
            
            itemView.findViewById<View>(R.id.btnPrint).setOnClickListener {
                val parts = monthYear.split(" ")
                if (parts.size == 2) {
                    generateProfessionalPDF(
                        title = "LAPORAN NERACA BULANAN",
                        subtitle = monthYear,
                        transactions = transactions,
                        initialBalance = prevBal
                    )
                }
            }
            llMonthly.addView(itemView)
        }
    }

    private fun generateMonthlyPDFWithBalance(month: String, year: String, initialBalance: Long) {
        val monthShort = when(month) {
            "Januari" -> "Jan"
            "Februari" -> "Feb"
            "Maret" -> "Mar"
            "April" -> "Apr"
            "Mei" -> "Mei"
            "Juni" -> "Jun"
            "Juli" -> "Jul"
            "Agustus" -> "Agu"
            "September" -> "Sep"
            "Oktober" -> "Okt"
            "November" -> "Nov"
            "Desember" -> "Des"
            else -> ""
        }

        val filteredData = allTransactions.filter { 
            it.date.contains(monthShort) && it.date.contains(year)
        }

        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        val paint = Paint()

        val totalIncome = filteredData.filter { it.isIncome }.sumOf { it.amount }
        val totalExpense = filteredData.filter { !it.isIncome }.sumOf { it.amount }
        val finalBalance = initialBalance + totalIncome - totalExpense

        paint.textSize = 20f
        paint.isFakeBoldText = true
        canvas.drawText("LAPORAN KEUANGAN KELAS", 50f, 50f, paint)
        
        paint.textSize = 14f
        paint.isFakeBoldText = false
        canvas.drawText("Periode: $month $year", 50f, 75f, paint)

        var yPos = 110f
        paint.textSize = 12f
        canvas.drawText("Saldo Awal (Bulan Lalu): Rp $initialBalance", 50f, yPos, paint)
        yPos += 30f

        // Header Tabel
        paint.isFakeBoldText = true
        canvas.drawText("Tanggal", 50f, yPos, paint)
        canvas.drawText("Keterangan", 140f, yPos, paint)
        canvas.drawText("Tipe", 380f, yPos, paint)
        canvas.drawText("Jumlah", 480f, yPos, paint)
        
        yPos += 10f
        canvas.drawLine(50f, yPos, 550f, yPos, paint)
        yPos += 25f
        paint.isFakeBoldText = false

        for (transaction in filteredData) {
            canvas.drawText(transaction.date, 50f, yPos, paint)
            val title = if (transaction.title.length > 30) transaction.title.substring(0, 27) + "..." else transaction.title
            canvas.drawText(title, 140f, yPos, paint)
            canvas.drawText(if (transaction.isIncome) "Masuk" else "Keluar", 380f, yPos, paint)
            canvas.drawText("Rp ${transaction.amount}", 480f, yPos, paint)
            yPos += 25f
            if (yPos > 700) break
        }

        yPos += 10f
        canvas.drawLine(50f, yPos, 550f, yPos, paint)
        yPos += 30f

        paint.isFakeBoldText = true
        canvas.drawText("RINGKASAN:", 50f, yPos, paint)
        yPos += 25f
        paint.isFakeBoldText = false
        canvas.drawText("Total Pemasukan Bulan Ini", 50f, yPos, paint)
        canvas.drawText(": Rp $totalIncome", 250f, yPos, paint)
        yPos += 20f
        canvas.drawText("Total Pengeluaran Bulan Ini", 50f, yPos, paint)
        canvas.drawText(": Rp $totalExpense", 250f, yPos, paint)
        yPos += 30f
        
        paint.isFakeBoldText = true
        paint.textSize = 14f
        canvas.drawText("SALDO AKHIR", 50f, yPos, paint)
        canvas.drawText(": Rp $finalBalance", 250f, yPos, paint)

        pdfDocument.finishPage(page)
        val fileName = "Laporan_${month}_${year}.pdf"
        val file = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), fileName)
        try {
            pdfDocument.writeTo(FileOutputStream(file))
            Toast.makeText(this, "PDF disimpan: $fileName", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            pdfDocument.close()
        }
    }

    private fun updateWeeklyReportsList() {
        val llWeekly = layoutReports.findViewById<LinearLayout>(R.id.llWeeklyReports)
        llWeekly.removeAllViews()

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        val monthTransactions = allTransactions.filter {
            val date = try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
            val cal = Calendar.getInstance()
            if (date != null) cal.time = date
            cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear
        }

        val weeklyTransactions = monthTransactions.groupBy {
            val date = try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
            val cal = Calendar.getInstance()
            if (date != null) cal.time = date
            cal.get(Calendar.WEEK_OF_MONTH)
        }.toList().sortedByDescending { it.first }

        weeklyTransactions.forEach { (week, transactions) ->
            val itemView = LayoutInflater.from(this).inflate(R.layout.item_report_weekly, llWeekly, false)
            itemView.findViewById<TextView>(R.id.tvWeekNumber).text = "MINGGU KE-$week"
            
            val dates = transactions.mapNotNull { 
                try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
            }.sorted()
            
            if (dates.isNotEmpty()) {
                val rangeFormat = SimpleDateFormat("dd", Locale("id", "ID"))
                val fullFormat = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
                itemView.findViewById<TextView>(R.id.tvDateRange).text = "${rangeFormat.format(dates.first())} - ${fullFormat.format(dates.last())}"
            }

            itemView.findViewById<View>(R.id.btnPrintWeekly).setOnClickListener {
                val weekNum = week
                val dates = transactions.mapNotNull { 
                    try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
                }.sorted()
                
                val dateRange = if (dates.isNotEmpty()) {
                    val rangeFormat = SimpleDateFormat("dd", Locale("id", "ID"))
                    val fullFormat = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
                    "${rangeFormat.format(dates.first())} - ${fullFormat.format(dates.last())}"
                } else "Minggu $week"

                generateProfessionalPDF(
                    title = "LAPORAN NERACA MINGGUAN",
                    subtitle = "Minggu Ke-$weekNum ($dateRange)",
                    transactions = transactions,
                    initialBalance = 0L // For weekly, we show only weekly balance or could calculate cumulative
                )
            }
            llWeekly.addView(itemView)
        }
    }

    private fun generateProfessionalPDF(
        title: String,
        subtitle: String,
        transactions: List<Transaction>,
        initialBalance: Long
    ) {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        val paint = Paint()
        
        // Colors
        val colorPrimary = getColor(R.color.primary_blue)
        val colorIncome = 0xFF2ECC71.toInt() // Success Green
        val colorExpense = 0xFFE74C3C.toInt() // Status Red
        val colorHeaderBg = 0xFFF8F9FA.toInt()

        // 1. HEADER
        paint.color = colorPrimary
        paint.textSize = 22f
        paint.isFakeBoldText = true
        canvas.drawText(title, 50f, 60f, paint)

        paint.color = 0xFF7F8C8D.toInt() // Grey
        paint.textSize = 12f
        paint.isFakeBoldText = false
        canvas.drawText("Bendahara Kelas - XI MPA 2", 50f, 80f, paint)
        
        paint.color = 0xFF2C3E50.toInt()
        paint.isFakeBoldText = true
        canvas.drawText("PERIODE: ${subtitle.uppercase()}", 50f, 105f, paint)
        
        paint.color = colorPrimary
        paint.strokeWidth = 2f
        canvas.drawLine(50f, 115f, 545f, 115f, paint)

        // 2. SUMMARY CARDS (Pemasukan, Pengeluaran, Saldo)
        val totalInc = transactions.filter { it.isIncome }.sumOf { it.amount }
        val totalExp = transactions.filter { !it.isIncome }.sumOf { it.amount }
        val finalBal = initialBalance + totalInc - totalExp

        // Card Pemasukan
        drawSummaryCard(canvas, 50f, 130f, 150f, 70f, "TOTAL PEMASUKAN", "Rp $totalInc", colorIncome)
        // Card Pengeluaran
        drawSummaryCard(canvas, 210f, 130f, 150f, 70f, "TOTAL PENGELUARAN", "Rp $totalExp", colorExpense)
        // Card Saldo (Primary Color)
        drawSummaryCard(canvas, 370f, 130f, 175f, 70f, "SALDO AKHIR", "Rp $finalBal", colorPrimary, isSolid = true)

        // 3. TABLE
        var yPos = 240f
        paint.color = 0xFF2C3E50.toInt()
        paint.textSize = 14f
        paint.isFakeBoldText = true
        canvas.drawText("Rincian Transaksi", 50f, yPos, paint)
        
        yPos += 20f
        // Table Header Background
        paint.color = colorHeaderBg
        canvas.drawRect(50f, yPos, 545f, yPos + 30f, paint)
        
        paint.color = 0xFF7F8C8D.toInt()
        paint.textSize = 10f
        paint.isFakeBoldText = true
        canvas.drawText("TANGGAL", 60f, yPos + 20f, paint)
        canvas.drawText("KETERANGAN", 150f, yPos + 20f, paint)
        canvas.drawText("JUMLAH", 480f, yPos + 20f, paint)
        
        yPos += 35f
        paint.isFakeBoldText = false
        paint.textSize = 11f
        
        for (tx in transactions) {
            paint.color = 0xFF2C3E50.toInt()
            canvas.drawText(tx.date, 60f, yPos, paint)
            
            val displayTitle = if (tx.title.length > 35) tx.title.substring(0, 32) + "..." else tx.title
            canvas.drawText(displayTitle, 150f, yPos, paint)
            
            if (tx.isIncome) {
                paint.color = colorIncome
                canvas.drawText("Rp ${tx.amount}", 480f, yPos, paint)
            } else {
                paint.color = colorExpense
                canvas.drawText("- Rp ${tx.amount}", 480f, yPos, paint)
            }
            
            yPos += 25f
            if (yPos > 700) break
        }

        // Total Akhir Line
        canvas.drawLine(50f, yPos, 545f, yPos, paint)
        yPos += 25f
        paint.isFakeBoldText = true
        paint.color = 0xFF2C3E50.toInt()
        canvas.drawText("TOTAL AKHIR", 380f, yPos, paint)
        paint.color = colorPrimary
        canvas.drawText("Rp $finalBal", 480f, yPos, paint)

        // 4. SIGNATURES
        yPos = 750f
        paint.color = 0xFF2C3E50.toInt()
        paint.isFakeBoldText = false
        canvas.drawText("Mengetahui,", 100f, yPos, paint)
        canvas.drawText("Wali Kelas XI MPA 2", 100f, yPos + 15f, paint)
        
        canvas.drawText("Bogor, ${SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID")).format(Date())}", 380f, yPos - 30f, paint)
        canvas.drawText("Bendahara Kelas,", 380f, yPos, paint)
        
        yPos += 60f
        paint.isFakeBoldText = true
        canvas.drawText("Dra. Siti Aminah", 100f, yPos, paint)
        canvas.drawText("Andi Wijaya", 380f, yPos, paint)
        
        paint.isFakeBoldText = false
        paint.textSize = 9f
        canvas.drawText("NIP. 19700101 200001 2 001", 100f, yPos + 12f, paint)
        canvas.drawText("NIS. 22204001", 380f, yPos + 12f, paint)

        pdfDocument.finishPage(page)
        
        val fileName = "${title.replace(" ", "_")}_${subtitle.replace(" ", "_")}.pdf"
        val file = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), fileName)
        try {
            pdfDocument.writeTo(FileOutputStream(file))
            Toast.makeText(this, "PDF Berhasil Dibuat: $fileName", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            pdfDocument.close()
        }
    }

    private fun drawSummaryCard(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, label: String, value: String, color: Int, isSolid: Boolean = false) {
        val paint = Paint()
        if (isSolid) {
            paint.color = color
            canvas.drawRoundRect(x, y, x + w, y + h, 15f, 15f, paint)
            paint.color = 0xFFFFFFFF.toInt()
        } else {
            paint.color = 0xFFF8F9FA.toInt()
            canvas.drawRoundRect(x, y, x + w, y + h, 15f, 15f, paint)
            paint.color = color
        }
        
        paint.textSize = 9f
        paint.isFakeBoldText = true
        canvas.drawText(label, x + 10f, y + 25f, paint)
        
        paint.textSize = 14f
        canvas.drawText(value, x + 10f, y + 50f, paint)
    }

    private fun updateInsight() {
        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val lastMonth = if (currentMonth == 0) 11 else currentMonth - 1
        
        val currentMonthTransactions = allTransactions.filter {
            val date = try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
            val cal = Calendar.getInstance()
            if (date != null) cal.time = date
            cal.get(Calendar.MONTH) == currentMonth
        }
        
        val lastMonthTransactions = allTransactions.filter {
            val date = try { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).parse(it.date) } catch(e: Exception) { null }
            val cal = Calendar.getInstance()
            if (date != null) cal.time = date
            cal.get(Calendar.MONTH) == lastMonth
        }

        val currentIncome = currentMonthTransactions.filter { it.isIncome }.sumOf { it.amount }
        val lastIncome = lastMonthTransactions.filter { it.isIncome }.sumOf { it.amount }

        val tvInsight = layoutReports.findViewById<TextView>(R.id.tvInsight)
        if (lastIncome > 0) {
            val diff = ((currentIncome - lastIncome).toFloat() / lastIncome * 100).toInt()
            if (diff >= 0) {
                tvInsight.text = "“Pemasukan bulan ini meningkat $diff% dari bulan lalu.”"
            } else {
                tvInsight.text = "“Pemasukan bulan ini menurun ${Math.abs(diff)}% dari bulan lalu.”"
            }
        } else {
            tvInsight.text = "“Mulai catat transaksi untuk mendapatkan insight keuangan.”"
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun updateTrackingSummary() {
        val spinnerMonth = layoutTracking.findViewById<AutoCompleteTextView>(R.id.spinnerMonth)
        val spinnerYear = layoutTracking.findViewById<AutoCompleteTextView>(R.id.spinnerYear)
        
        val month = spinnerMonth.text.toString()
        val year = spinnerYear.text.toString()
        
        if (month.isEmpty() || year.isEmpty()) return

        val monthShort = when(month) {
            "Januari" -> "Jan"
            "Februari" -> "Feb"
            "Maret" -> "Mar"
            "April" -> "Apr"
            "Mei" -> "Mei"
            "Juni" -> "Jun"
            "Juli" -> "Jul"
            "Agustus" -> "Agu"
            "September" -> "Sep"
            "Oktober" -> "Okt"
            "November" -> "Nov"
            "Desember" -> "Des"
            else -> ""
        }

        val filtered = allTransactions.filter { it.date.contains(monthShort) && it.date.contains(year) }
        val income = filtered.filter { it.isIncome }.sumOf { it.amount }
        val expense = filtered.filter { !it.isIncome }.sumOf { it.amount }

        val llSummary = layoutTracking.findViewById<View>(R.id.llTrackingSummary)
        val tvIncome = layoutTracking.findViewById<TextView>(R.id.tvTrackingIncome)
        val tvExpense = layoutTracking.findViewById<TextView>(R.id.tvTrackingExpense)

        llSummary.visibility = View.VISIBLE
        tvIncome.text = "Rp $income"
        tvExpense.text = "Rp $expense"
    }

    private fun observeTransactions() {
        lifecycleScope.launch {
            db.transactionDao().getAllTransactions().collectLatest { transactions ->
                allTransactions.clear()
                allTransactions.addAll(transactions)
                homeAdapter.updateData(allTransactions.take(5))
                updateTrackingList()
                if (layoutReports.visibility == View.VISIBLE) {
                    updateReportsData()
                }
            }
        }

        lifecycleScope.launch {
            combine(
                db.transactionDao().getTotalIncome(),
                db.transactionDao().getTotalExpense()
            ) { income, expense ->
                val totalIncome = income ?: 0L
                val totalExpense = expense ?: 0L
                val balance = totalIncome - totalExpense
                Triple(totalIncome, totalExpense, balance)
            }.collect { (income, expense, balance) ->
                layoutHome.findViewById<TextView>(R.id.tvTotalPemasukan).text = "↑ Rp $income"
                layoutHome.findViewById<TextView>(R.id.tvTotalPengeluaran).text = "↓ Rp $expense"
                layoutHome.findViewById<TextView>(R.id.tvTotalSaldo).text = "Rp $balance"
                
                // Update Reports UI summary
                layoutReports.findViewById<TextView>(R.id.tvReportTotalSaldo).text = "Rp $balance"
                val calendar = Calendar.getInstance()
                val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale("id", "ID"))
                layoutReports.findViewById<TextView>(R.id.tvReportMonthYear).text = monthYearFormat.format(calendar.time)
            }
        }
    }

    private fun observeStudents() {
        lifecycleScope.launch {
            db.studentDao().getAllStudents().collectLatest { students ->
                allStudents.clear()
                allStudents.addAll(students)
                studentAdapter.updateData(allStudents)
            }
        }
    }

    private fun setupStudentsUI() {
        val rvStudents = layoutStudents.findViewById<RecyclerView>(R.id.rvStudents)
        studentAdapter = StudentAdapter(allStudents) { student ->
            lifecycleScope.launch {
                db.studentDao().deleteStudent(student)
                Toast.makeText(this@MainActivity, "Siswa dihapus", Toast.LENGTH_SHORT).show()
            }
        }
        rvStudents.layoutManager = LinearLayoutManager(this)
        rvStudents.adapter = studentAdapter

        layoutStudents.findViewById<View>(R.id.fabAddStudent).setOnClickListener {
            showAddStudentDialog()
        }
    }

    private fun showAddStudentDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_student, null)
        val dialog = AlertDialog.Builder(this, R.style.Theme_DigitalClassTreasurer)
            .setView(dialogView)
            .create()

        val etName = dialogView.findViewById<TextInputEditText>(R.id.etStudentName)
        val etId = dialogView.findViewById<TextInputEditText>(R.id.etStudentId)
        val toggleGender = dialogView.findViewById<MaterialButtonToggleGroup>(R.id.toggleGender)
        val btnSave = dialogView.findViewById<View>(R.id.btnSaveStudent)
        val btnCancel = dialogView.findViewById<View>(R.id.btnCancelStudent)

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val name = etName.text.toString()
            val id = etId.text.toString()
            val gender = if (toggleGender.checkedButtonId == R.id.btnMale) "L" else "P"

            if (name.isNotEmpty()) {
                val newStudent = Student(name = name, studentId = id, gender = gender)
                lifecycleScope.launch {
                    db.studentDao().insertStudent(newStudent)
                    dialog.dismiss()
                    Toast.makeText(this@MainActivity, "Siswa ditambahkan", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Nama tidak boleh kosong", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private fun setupSettingsUI() {
        layoutSettings.findViewById<View>(R.id.btnEdit).setOnClickListener {
            showEditProfileDialog()
        }
        layoutSettings.findViewById<View>(R.id.cardAccount).setOnClickListener {
            showStudents()
        }
        
        observeUser()
    }

    private fun observeUser() {
        lifecycleScope.launch {
            db.userDao().getUser().collectLatest { user ->
                user?.let {
                    layoutSettings.findViewById<TextView>(R.id.tvProfileName).text = it.name
                    layoutSettings.findViewById<TextView>(R.id.tvProfileRoleClass).text = "${it.role} • ${it.className}"
                }
            }
        }
    }

    private fun showEditProfileDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_profile, null)
        val dialog = AlertDialog.Builder(this, R.style.Theme_DigitalClassTreasurer)
            .setView(dialogView)
            .create()

        val etName = dialogView.findViewById<TextInputEditText>(R.id.etName)
        val etRole = dialogView.findViewById<TextInputEditText>(R.id.etRole)
        val etClass = dialogView.findViewById<TextInputEditText>(R.id.etClass)
        val etEmail = dialogView.findViewById<TextInputEditText>(R.id.etEmail)
        val etNisn = dialogView.findViewById<TextInputEditText>(R.id.etNisn)
        val etPassword = dialogView.findViewById<TextInputEditText>(R.id.etPassword)
        val btnSave = dialogView.findViewById<View>(R.id.btnSaveProfile)
        val btnCancel = dialogView.findViewById<View>(R.id.btnCancelProfile)

        lifecycleScope.launch {
            val user = db.userDao().getUserSync()
            user?.let {
                etName.setText(it.name)
                etRole.setText(it.role)
                etClass.setText(it.className)
                etEmail.setText(it.email)
                etNisn.setText(it.nisn)
                etPassword.setText(it.password)
            }
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val name = etName.text.toString()
            val role = etRole.text.toString()
            val className = etClass.text.toString()
            val email = etEmail.text.toString()
            val nisn = etNisn.text.toString()
            val password = etPassword.text.toString()

            if (name.isNotEmpty() && email.isNotEmpty() && password.isNotEmpty()) {
                val updatedUser = User(name = name, role = role, className = className, email = email, nisn = nisn, password = password)
                lifecycleScope.launch {
                    db.userDao().insertOrUpdateUser(updatedUser)
                    dialog.dismiss()
                    Toast.makeText(this@MainActivity, "Profil diperbarui", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Nama, Email, dan Password wajib diisi", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private fun showHome() {
        layoutHome.visibility = View.VISIBLE
        layoutTracking.visibility = View.GONE
        layoutReports.visibility = View.GONE
        layoutSettings.visibility = View.GONE
        layoutStudents.visibility = View.GONE
    }

    private fun showTracking() {
        layoutHome.visibility = View.GONE
        layoutTracking.visibility = View.VISIBLE
        layoutReports.visibility = View.GONE
        layoutSettings.visibility = View.GONE
        layoutStudents.visibility = View.GONE
    }

    private fun showReports() {
        layoutHome.visibility = View.GONE
        layoutTracking.visibility = View.GONE
        layoutReports.visibility = View.VISIBLE
        layoutSettings.visibility = View.GONE
        layoutStudents.visibility = View.GONE
        updateReportsData()
    }

    private fun showSettings() {
        layoutHome.visibility = View.GONE
        layoutTracking.visibility = View.GONE
        layoutReports.visibility = View.GONE
        layoutSettings.visibility = View.VISIBLE
        layoutStudents.visibility = View.GONE
    }

    private fun showStudents() {
        layoutHome.visibility = View.GONE
        layoutTracking.visibility = View.GONE
        layoutReports.visibility = View.GONE
        layoutSettings.visibility = View.GONE
        layoutStudents.visibility = View.VISIBLE
    }
}
