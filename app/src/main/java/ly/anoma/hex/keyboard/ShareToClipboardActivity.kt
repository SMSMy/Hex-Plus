package ly.anoma.hex.keyboard

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.anoma.hex.HexTheme
import ly.anoma.hex.R
import ly.anoma.hex.typing.TypingPreferences

/** Pure JVM-testable helper for Share to Hex+ Clipboard activity and enabled-state toggling. */
internal object ShareToClipboard {
    private fun aliasComponent(context: Context) = ComponentName(context, ShareToClipboardActivity::class.java)

    fun enabled(context: Context): Boolean =
        context.packageManager.getComponentEnabledSetting(aliasComponent(context)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setEnabled(context: Context, on: Boolean) {
        runCatching {
            context.packageManager.setComponentEnabledSetting(
                aliasComponent(context),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    fun extractSharedText(intent: Intent?): String? {
        if (intent == null) return null
        return extractSharedText(
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            intent.getStringExtra(Intent.EXTRA_SUBJECT),
        )
    }

    fun extractSharedText(rawText: String?, subject: String?): String? {
        if (!rawText.isNullOrBlank()) return rawText
        return subject?.takeIf { it.isNotBlank() }
    }

    fun prepareSaveText(raw: String, cleanLinks: Boolean): String =
        SmartPaste.smartTransform(raw.trim(), cleanLinks)

    fun typeLabelRes(type: ClipContentType): Int = when (type) {
        ClipContentType.Url -> R.string.clipboard_type_url
        ClipContentType.Email -> R.string.clipboard_type_email
        ClipContentType.Phone -> R.string.clipboard_type_phone
        ClipContentType.Iban -> R.string.clipboard_type_iban
        ClipContentType.Otp -> R.string.clipboard_type_otp
        ClipContentType.Text -> R.string.clipboard_type_text
    }
}

/** Android share target (`ACTION_SEND` for text/plain and images): quick confirmation card to save shared text or
 * image into Hex+'s AES-256 encrypted clipboard history (with optional Clean Link and Hidden toggles). */
class ShareToClipboardActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!TypingPreferences(this).shareToClipboard) {
            finish()
            return
        }
        enableEdgeToEdge()
        val rawIntent = intent
        val rawText = ShareToClipboard.extractSharedText(rawIntent)
        val streamUri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            rawIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            rawIntent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val mime = rawIntent.type ?: "text/plain"
        if (rawText.isNullOrBlank() && streamUri == null) {
            finish()
            return
        }
        setContent {
            HexTheme {
                ShareToClipboardSheet(
                    rawText = rawText,
                    imageUri = streamUri,
                    mimeType = mime,
                    onDismiss = { finish() },
                    onSave = { text, uri, clean, pinned, hidden ->
                        val app = applicationContext
                        val savedMime = mime
                        val typing = TypingPreferences(app)
                        val executor = Executors.newSingleThreadExecutor()
                        executor.execute {
                            try {
                                if (!typing.clipboardHistory) typing.clipboardHistory = true
                                val ok = when {
                                    text != null -> ClipboardHistory.addExplicitText(
                                        app, text, pinned = pinned, hidden = hidden,
                                    )
                                    uri != null -> ClipboardHistory.addExplicitImage(
                                        app, uri, savedMime, pinned = pinned, hidden = hidden,
                                    )
                                    else -> false
                                }
                                runOnUiThread {
                                    Toast.makeText(
                                        app,
                                        if (ok) getString(
                                            if (pinned) R.string.share_to_clipboard_saved_pinned
                                            else R.string.share_to_clipboard_saved,
                                        ) else getString(R.string.share_to_clipboard_failed),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    finish()
                                }
                            } finally {
                                executor.shutdown()
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ShareToClipboardSheet(
    rawText: String?,
    imageUri: Uri?,
    @Suppress("UNUSED_PARAMETER") mimeType: String,
    onDismiss: () -> Unit,
    onSave: (String?, Uri?, Boolean, Boolean, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val hasTracking = remember(rawText) { rawText?.let { SmartPaste.stripTrackingParams(it) != null } == true }
    var cleanLinks by remember(hasTracking) { mutableStateOf(hasTracking) }
    var hidden by remember { mutableStateOf(false) }
    var bitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    val detectedType = remember(rawText) {
        if (rawText != null) SmartPaste.classify(if (cleanLinks) SmartPaste.smartTransform(rawText, true) else rawText) else ClipContentType.Text
    }
    LaunchedEffect(imageUri) {
        if (imageUri != null && rawText == null) {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                    context.contentResolver.openInputStream(imageUri)?.use {
                        android.graphics.BitmapFactory.decodeStream(it, null, opts)
                    }
                }.getOrNull()
            }
        }
    }
    Surface(Modifier.fillMaxSize().background(colorResource(R.color.page))) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painterResource(R.drawable.ic_clipboard),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    colorFilter = ColorFilter.tint(colorResource(R.color.ink)),
                )
                Text(
                    text = stringResource(R.string.share_to_clipboard_title),
                    color = colorResource(R.color.ink),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    modifier = Modifier.weight(1f),
                )
            }

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(colorResource(R.color.sheet)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(ShareToClipboard.typeLabelRes(detectedType)),
                        color = colorResource(R.color.toggle_on),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                } else if (rawText != null) {
                    val preview = if (cleanLinks) SmartPaste.smartTransform(rawText.trim(), true) else rawText.trim()
                    Text(
                        text = preview,
                        color = colorResource(R.color.ink),
                        fontSize = 15.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (hasTracking) {
                SaveOptionRow(
                    title = stringResource(R.string.share_to_clipboard_clean_links),
                    on = cleanLinks,
                    onClick = { cleanLinks = !cleanLinks },
                )
            }
            SaveOptionRow(
                title = stringResource(R.string.share_to_clipboard_hide),
                on = hidden,
                onClick = { hidden = !hidden },
            )

            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(colorResource(R.color.sheet))
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.ai_cancel), color = colorResource(R.color.ink), fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(colorResource(R.color.modifier))
                        .clickable(role = Role.Button) {
                            val text = rawText?.let { ShareToClipboard.prepareSaveText(it, cleanLinks) }
                            onSave(text, imageUri, cleanLinks, true, hidden)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.share_to_clipboard_save_pin), color = colorResource(R.color.ink), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(colorResource(R.color.ink))
                        .clickable(role = Role.Button) {
                            val text = rawText?.let { ShareToClipboard.prepareSaveText(it, cleanLinks) }
                            onSave(text, imageUri, cleanLinks, false, hidden)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.share_to_clipboard_save), color = colorResource(R.color.page), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun SaveOptionRow(title: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(colorResource(R.color.sheet))
            .border(1.dp, colorResource(R.color.rule), RoundedCornerShape(12.dp))
            .clickable(role = Role.Switch, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = colorResource(R.color.ink), fontSize = 15.sp, modifier = Modifier.weight(1f))
        Box(
            Modifier.size(38.dp, 23.dp)
                .background(colorResource(if (on) R.color.ink else R.color.modifier), RoundedCornerShape(50))
                .padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Spacer(Modifier.size(17.dp).background(colorResource(if (on) R.color.page else R.color.key), RoundedCornerShape(50)))
        }
    }
}
