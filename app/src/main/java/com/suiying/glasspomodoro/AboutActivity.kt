package com.suiying.glasspomodoro

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import java.io.File

class AboutActivity : GlassActivity() {

    private lateinit var updateStatus: TextView
    private var checking = false
    private var downloadDialog: AlertDialog? = null
    private var downloadCancelled = false
    private var pendingInstallFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.versionText).text = "版本 ${BuildConfig.VERSION_NAME}"
        updateStatus = findViewById(R.id.updateUrlText)

        findViewById<LinearLayout>(R.id.rowEmail).setOnClickListener { sendEmail() }
        findViewById<LinearLayout>(R.id.rowUpdate).setOnClickListener { checkForUpdates(manual = true) }
        findViewById<LinearLayout>(R.id.rowGitee).setOnClickListener { openUrl(GITEE_URL) }
        findViewById<LinearLayout>(R.id.rowGithub).setOnClickListener { openUrl(GITHUB_URL) }
        findViewById<LinearLayout>(R.id.rowGitlab).setOnClickListener { openUrl(GITLAB_URL) }
        findViewById<LinearLayout>(R.id.rowGitea).setOnClickListener { openUrl(GITEA_URL) }
        findViewById<LinearLayout>(R.id.rowGitcode).setOnClickListener { openUrl(GITCODE_URL) }

        // 打开关于页时自动检查一次更新
        checkForUpdates(manual = false)
    }

    override fun onResume() {
        super.onResume()
        val file = pendingInstallFile
        if (file != null && canInstallPackages()) {
            pendingInstallFile = null
            launchInstaller(file)
        }
    }

    private fun checkForUpdates(manual: Boolean) {
        if (checking || downloadDialog != null) return
        checking = true
        updateStatus.text = "正在自动检查更新（测速五个平台）…"

        UpdateChecker.checkAll { results ->
            if (isFinishing || isDestroyed) return@checkAll
            checking = false

            if (results.isEmpty()) {
                updateStatus.text = "检查更新失败，点击重试"
                if (manual) {
                    showSimpleDialog(
                        "检查更新失败",
                        "无法连接更新服务器，请检查网络后重试，或在下方选择平台手动查看发布页。"
                    )
                }
                return@checkAll
            }

            val best = results.first()
            val current = BuildConfig.VERSION_NAME
            val others = results.drop(1).joinToString("、") { "${it.source} ${it.latencyMs}ms" }

            if (UpdateChecker.isNewer(best.version, current)) {
                updateStatus.text = "发现新版本 ${best.version} · ${best.source}（${best.latencyMs} ms）"
                showUpdateDialog(best, results, others)
            } else {
                updateStatus.text = "已是最新版本 $current · ${best.source}（${best.latencyMs} ms）"
                if (manual) {
                    val message = buildString {
                        append("当前版本 $current 已是最新。\n")
                        append("已并发测速五个平台，自动选择延迟最低的可用源：${best.source}（${best.latencyMs} ms）")
                        if (others.isNotEmpty()) append("\n其他可用：$others")
                    }
                    showSimpleDialog("检查完成", message)
                }
            }
        }
    }

    private fun showUpdateDialog(best: UpdateInfo, results: List<UpdateInfo>, others: String) {
        val notes = best.notes.trim().ifEmpty { "暂无更新说明" }
        val message = buildString {
            append("来源：${best.source}（延迟 ${best.latencyMs} ms）")
            if (others.isNotEmpty()) append("\n备选：$others")
            append("\n\n$notes")
        }
        AlertDialog.Builder(this)
            .setTitle("发现新版本 ${best.version}")
            .setMessage(message)
            .setPositiveButton("立即更新") { _, _ -> startUpdate(best, results) }
            .setNegativeButton("稍后", null)
            .show()
    }

    /** 应用内直接下载 APK，完成后调起系统安装器，无需跳转浏览器。 */
    private fun startUpdate(best: UpdateInfo, results: List<UpdateInfo>) {
        if (downloadDialog != null) return
        downloadCancelled = false

        val view = layoutInflater.inflate(R.layout.dialog_download, null)
        val infoView = view.findViewById<TextView>(R.id.downloadInfo)
        val progressBar = view.findViewById<ProgressBar>(R.id.downloadProgress)
        val percentView = view.findViewById<TextView>(R.id.downloadPercent)
        infoView.text = "版本 ${best.version} · 正在选择最快平台…"

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(false)
            .setNegativeButton("取消") { d, _ ->
                downloadCancelled = true
                downloadDialog = null
                d.dismiss()
            }
            .create()
        dialog.show()
        downloadDialog = dialog

        UpdateChecker.downloadUpdate(
            context = this,
            results = results,
            tag = best.tag,
            isCancelled = { downloadCancelled },
            onProgress = { source, percent ->
                progressBar.progress = percent
                percentView.text = "$percent%"
                infoView.text = "版本 ${best.version} · 下载源 $source"
            },
            onComplete = { file ->
                if (downloadCancelled) return@downloadUpdate
                if (isFinishing || isDestroyed) return@downloadUpdate
                downloadDialog?.dismiss()
                downloadDialog = null

                if (file != null) {
                    updateStatus.text = "已下载 ${file.name}，等待安装"
                    installWithPermission(file)
                } else {
                    updateStatus.text = "更新下载失败，点击检查更新重试"
                    AlertDialog.Builder(this)
                        .setTitle("下载失败")
                        .setMessage("所有平台的下载地址都不可用，请检查网络后重试。")
                        .setPositiveButton("重试") { _, _ -> startUpdate(best, results) }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }
        )
    }

    private fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()

    private fun installWithPermission(file: File) {
        if (!canInstallPackages()) {
            pendingInstallFile = file
            AlertDialog.Builder(this)
                .setTitle("需要安装权限")
                .setMessage("安装更新需要允许「安装未知应用」。点击「去设置」开启后返回本页会自动继续安装。")
                .setPositiveButton("去设置") { _, _ ->
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(this, "无法打开安装权限设置", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("取消") { _, _ -> pendingInstallFile = null }
                .show()
            return
        }
        launchInstaller(file)
    }

    private fun launchInstaller(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = ClipData.newRawUri("apk", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "无法启动安装：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun tryOpenUrl(url: String): Boolean =
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }

    private fun showSimpleDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("确定", null)
            .show()
    }

    private fun openUrl(url: String) {
        if (!tryOpenUrl(url)) {
            Toast.makeText(this, "未找到可用的浏览器", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendEmail() {
        val email = getString(R.string.developer_email)
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))
            .putExtra(Intent.EXTRA_SUBJECT, "玻璃番茄钟反馈")
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("邮箱", email))
            Toast.makeText(this, "已复制邮箱：$email", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val GITEE_URL = "https://gitee.com/fragmentary-shadow/GlassPomodoro"
        const val GITHUB_URL = "https://github.com/3541753422/GlassPomodoro"
        const val GITLAB_URL = "https://gitlab.com/3541753422/GlassPomodoro"
        const val GITEA_URL = "https://gitea.com/suiying1120/GlassPomodoro"
        const val GITCODE_URL = "https://gitcode.com/suiying112/GlassPomodoro"
    }
}
