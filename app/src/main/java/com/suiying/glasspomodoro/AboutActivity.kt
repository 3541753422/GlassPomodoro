package com.suiying.glasspomodoro

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class AboutActivity : GlassActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.versionText).text = "版本 ${BuildConfig.VERSION_NAME}"
        findViewById<TextView>(R.id.updateUrlText).text = UPDATE_URL

        findViewById<LinearLayout>(R.id.rowEmail).setOnClickListener { sendEmail() }
        findViewById<LinearLayout>(R.id.rowUpdate).setOnClickListener { openUrl(UPDATE_URL) }
        findViewById<LinearLayout>(R.id.rowGitee).setOnClickListener { openUrl(GITEE_URL) }
        findViewById<LinearLayout>(R.id.rowGithub).setOnClickListener { openUrl(GITHUB_URL) }
        findViewById<LinearLayout>(R.id.rowGitlab).setOnClickListener { openUrl(GITLAB_URL) }
        findViewById<LinearLayout>(R.id.rowGitea).setOnClickListener { openUrl(GITEA_URL) }
        findViewById<LinearLayout>(R.id.rowGitcode).setOnClickListener { openUrl(GITCODE_URL) }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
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
        const val UPDATE_URL = "https://gitee.com/fragmentary-shadow/GlassPomodoro/releases/latest"
        const val GITEE_URL = "https://gitee.com/fragmentary-shadow/GlassPomodoro"
        const val GITHUB_URL = "https://github.com/3541753422/GlassPomodoro"
        const val GITLAB_URL = "https://gitlab.com/3541753422/GlassPomodoro"
        const val GITEA_URL = "https://gitea.com/suiying1120/GlassPomodoro"
        const val GITCODE_URL = "https://gitcode.com/suiying112/GlassPomodoro"
    }
}
