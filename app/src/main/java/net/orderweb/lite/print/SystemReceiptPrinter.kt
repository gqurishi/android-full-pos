package net.orderweb.lite.print

import android.app.Activity
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Prints through Android's print service (Wi-Fi printers, or Save as PDF).
 * Needs an Activity context, because Android shows its print dialog.
 */
class SystemReceiptPrinter(private val activity: Activity) : ReceiptPrinter {
    // Held until printing starts, so the WebView is not collected mid-layout.
    private var pending: WebView? = null

    override suspend fun print(jobName: String, build: (width: Int) -> Receipt): String? = withContext(Dispatchers.Main) {
        val receipt = build(42)
        runCatching {
            val html = buildString {
                append("<html><body style='margin:0'><pre style='font-family:monospace;font-size:11px;line-height:1.35'>")
                receipt.lines.forEach { append(TextUtils.htmlEncode(it)).append('\n') }
                append("</pre></body></html>")
            }
            val webView = WebView(activity).also { pending = it }
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    val manager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
                    manager.print(
                        jobName,
                        view.createPrintDocumentAdapter(jobName),
                        PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A6).build(),
                    )
                    pending = null
                }
            }
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            null
        }.getOrElse { "Could not open printing: ${it.message}" }
    }
}
