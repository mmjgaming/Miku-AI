package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.MikuAiConfig
import com.example.data.auth.CustomTabHelper
import com.example.data.model.AppLanguage
import com.example.data.model.GuestAiQuota
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ProAccent = Color(0xFFA78BFA)

@Composable
fun MikuProBadge(
    isLocked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = ProAccent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, ProAccent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (isLocked) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Requires Miku Account sign-in",
                    tint = ProAccent,
                    modifier = Modifier.size(10.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Miku Pro unlocked",
                    tint = ProAccent,
                    modifier = Modifier.size(10.dp)
                )
            }
            Text(
                text = "PRO",
                style = MaterialTheme.typography.labelSmall,
                color = ProAccent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun MikuProAuthDialog(
    language: AppLanguage,
    isSignedInWithOtherProvider: Boolean,
    onSignInWithMiku: () -> Unit,
    onSignUpWithMiku: () -> Unit,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BN
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = ProAccent
            )
        },
        title = {
            Text(
                text = if (isBn) "Miku Pro আনলক করুন" else "Unlock Miku Pro"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isBn) {
                        "Miku Pro ব্যবহার করতে আপনার Miku Account দিয়ে সাইন ইন করুন।"
                    } else {
                        "Sign in with your Miku Account to unlock Miku Pro's coding & animation studio."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                ProFeatureRow(
                    icon = Icons.Rounded.Code,
                    text = if (isBn) "সম্পূর্ণ অ্যাপ ও ফুল-স্ট্যাক কোড তৈরি" else "Full-stack code, architecture & debugging"
                )
                ProFeatureRow(
                    icon = Icons.Rounded.PlayArrow,
                    text = if (isBn) "লাইভ HTML/CSS/JS ও SVG অ্যানিমেশন প্রিভিউ" else "Run HTML/CSS/JS & SVG animations in Live Preview"
                )
                ProFeatureRow(
                    icon = Icons.Rounded.Psychology,
                    text = if (isBn) "গভীর যুক্তি ও ধাপে ধাপে প্ল্যানিং" else "Deep reasoning & step-by-step build plans"
                )

                if (isSignedInWithOtherProvider) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = if (isBn) {
                                "আপনি Google দিয়ে লগইন আছেন, তবে Miku Pro-এর জন্য আলাদা Miku Account প্রয়োজন।"
                            } else {
                                "You're signed in with Google, but Miku Pro requires a Miku Account."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                TextButton(
                    onClick = onSignUpWithMiku,
                    modifier = Modifier.testTag("miku_pro_signup_button")
                ) {
                    Text(if (isBn) "নতুন Miku Account তৈরি করুন" else "Create a Miku Account")
                }

                TextButton(
                    onClick = { CustomTabHelper.openUrl(context, MikuAiConfig.TERMS_URL) },
                    modifier = Modifier.testTag("pro_dialog_terms_privacy_button")
                ) {
                    Text(
                        text = stringResource(R.string.terms_privacy_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSignInWithMiku,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ProAccent,
                    contentColor = Color(0xFF130F23)
                ),
                modifier = Modifier.testTag("miku_pro_signin_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(if (isBn) "Miku দিয়ে সাইন ইন" else "Sign in with Miku")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBn) "পরে" else "Not now")
            }
        }
    )
}

@Composable
private fun ProFeatureRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ProAccent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun GuestTrialLimitDialog(
    language: AppLanguage,
    guestQuota: GuestAiQuota,
    onSignInWithMiku: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BN
    val context = LocalContext.current
    val remaining = guestQuota.remainingCount
    val limit = guestQuota.limit
    val exhausted = guestQuota.isLimitReached
    val resetLabel = formatWeeklyResetLabel(guestQuota.resetsAtMs, isBn)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = when {
                    exhausted && isBn -> "সাপ্তাহিক ফ্রি সীমা শেষ ($limit/$limit)"
                    exhausted -> "Weekly free limit reached ($limit/$limit)"
                    isBn -> "আনলিমিটেড AI-এর জন্য সাইন ইন করুন"
                    else -> "Sign in for unlimited AI"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when {
                        exhausted && isBn ->
                            "সাইন ইন ছাড়াই এই সপ্তাহে আপনার ফ্রি $limit বার AI ব্যবহার শেষ হয়েছে ($resetLabel)। চালিয়ে যেতে Miku Account অথবা Google দিয়ে সাইন ইন করুন।"
                        exhausted ->
                            "You have used all $limit free AI requests for this week without signing in ($resetLabel). Sign in with Miku Account or Google for unlimited access."
                        isBn ->
                            "সাইন ইন ছাড়া প্রতি সপ্তাহে $limit বার ফ্রি AI ব্যবহার করতে পারবেন — বাকি আছে ${remaining}/$limit টি ($resetLabel)। আনলিমিটেড অ্যাক্সেসের জন্য সাইন ইন করুন।"
                        else ->
                            "Guests get up to $limit AI uses per week — you have $remaining/$limit left ($resetLabel). Sign in anytime for unlimited access."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onSignInWithGoogle,
                    modifier = Modifier.testTag("guest_limit_google_button")
                ) {
                    Text(if (isBn) "Google দিয়ে চালিয়ে যান" else "Continue with Google")
                }

                TextButton(
                    onClick = { CustomTabHelper.openUrl(context, MikuAiConfig.TERMS_URL) },
                    modifier = Modifier.testTag("guest_dialog_terms_privacy_button")
                ) {
                    Text(
                        text = stringResource(R.string.terms_privacy_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSignInWithMiku,
                modifier = Modifier.testTag("guest_limit_miku_button")
            ) {
                Text(if (isBn) "Miku দিয়ে সাইন ইন" else "Sign in with Miku")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBn) "পরে" else "Not now")
            }
        }
    )
}

internal fun formatWeeklyResetLabel(resetsAtMs: Long, isBn: Boolean): String {
    if (resetsAtMs <= 0L) {
        return if (isBn) "প্রতি ৭ দিনে রিসেট হয়" else "resets weekly"
    }
    val remainingMs = (resetsAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
    val totalHours = (remainingMs + 3_599_999L) / 3_600_000L
    val days = totalHours / 24L
    val hours = totalHours % 24L
    val dateStr = SimpleDateFormat("MMM d", Locale.US).format(Date(resetsAtMs))
    return if (isBn) {
        if (days > 0) "রিসেট ${days}দিন ${hours}ঘণ্টা পর ($dateStr)"
        else "রিসেট ${hours.coerceAtLeast(1)}ঘণ্টা পর ($dateStr)"
    } else {
        if (days > 0) "resets in ${days}d ${hours}h on $dateStr"
        else "resets in ${hours.coerceAtLeast(1)}h on $dateStr"
    }
}
