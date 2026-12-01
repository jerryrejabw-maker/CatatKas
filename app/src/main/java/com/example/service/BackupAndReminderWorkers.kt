package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.repository.FinanceRepository
import com.example.data.repository.UserPreferencesRepository
import com.example.domain.daysUntil
import com.example.domain.formatRupiah
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.first
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val CHANNEL_BILLS = "catatkas_bills"
private const val CHANNEL_BACKUP = "catatkas_backup"

class DailyBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success()
        val prefsRepo = UserPreferencesRepository(applicationContext)
        val financeRepo = FinanceRepository(applicationContext)

        return try {
            val bundle = financeRepo.fetchBackupBundle(uid).getOrThrow()
            val json = ReportExportManager.serializeBackupJson(bundle)
            val backupDir = File(applicationContext.filesDir, "backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val datedFile = File(backupDir, "catatkas_backup_$stamp.json")
            val latestFile = File(backupDir, "catatkas_backup_latest.json")
            datedFile.writeText(json)
            latestFile.writeText(json)

            val totalItems = bundle.transactions.size + bundle.bills.size
            val statusMsg = "Berhasil ($totalItems item tersimpan lokal & cloud)"
            prefsRepo.recordBackupResult(
                timestampMillis = System.currentTimeMillis(),
                path = latestFile.absolutePath,
                status = statusMsg
            )
            Result.success()
        } catch (e: Exception) {
            prefsRepo.recordBackupResult(
                timestampMillis = System.currentTimeMillis(),
                path = "",
                status = "Gagal cadangkan: ${e.localizedMessage ?: "Kesalahan jaringan"}"
            )
            Result.retry()
        }
    }
}

class BillReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success()
        val financeRepo = FinanceRepository(applicationContext)

        return try {
            val bills = financeRepo.observeBills(uid).first()
            val dueSoon = bills.filter { !it.paid && daysUntil(it.nextDueMillis) <= 3 }
            if (dueSoon.isNotEmpty() && hasNotificationPermission(applicationContext)) {
                ensureNotificationChannels(applicationContext)
                val first = dueSoon.first()
                val days = daysUntil(first.nextDueMillis)
                val dueInfo = when {
                    days < 0 -> "terlambat ${-days} hari"
                    days == 0 -> "jatuh tempo hari ini"
                    else -> "jatuh tempo $days hari lagi"
                }
                val message = if (dueSoon.size == 1) {
                    "${first.title} (${formatRupiah(first.amount)}) $dueInfo."
                } else {
                    "${dueSoon.size} tagihan perlu perhatian, termasuk ${first.title} ($dueInfo)."
                }

                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_BILLS)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Pengingat Tagihan CatatKas")
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()

                val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(2026, notification)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object WorkScheduler {
    private const val WORK_DAILY_BACKUP = "catatkas_daily_backup"
    private const val WORK_BILL_REMINDER = "catatkas_bill_reminder"

    fun syncDailyBackupSchedule(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_DAILY_BACKUP)
            return
        }
        val request = PeriodicWorkRequestBuilder<DailyBackupWorker>(24, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK_DAILY_BACKUP,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun ensureBillReminderSchedule(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val request = PeriodicWorkRequestBuilder<BillReminderWorker>(12, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(
            WORK_BILL_REMINDER,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun runImmediateBackup(context: Context) {
        val request = OneTimeWorkRequestBuilder<DailyBackupWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }
}

fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

fun ensureNotificationChannels(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val billChannel = NotificationChannel(
            CHANNEL_BILLS,
            context.getString(R.string.notification_channel_bills),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        val backupChannel = NotificationChannel(
            CHANNEL_BACKUP,
            context.getString(R.string.notification_channel_backup),
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(billChannel)
        nm.createNotificationChannel(backupChannel)
    }
}
