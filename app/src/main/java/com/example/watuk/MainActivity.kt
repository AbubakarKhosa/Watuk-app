package com.example.watuk

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong

// ---------------------------------------------------------------------------
//  CALCULATION ENGINE
// ---------------------------------------------------------------------------
data class WatukResult(
    val totalKg: Double,
    val maundsPart: Double,
    val kgsPart: Double,
    val roundedMaunds: Double,
    val maundCut: Double,
    val lupCut: Double,
    val finalKg: Double,
    val finalMaunds: Double,
    val finalKgs: Double,
    val roundedUp: Boolean
)

fun r2(n: Double): Double = (n * 100.0).roundToLong() / 100.0

fun calculate(
    maunds: Double,
    kgs: Double,
    maundSize: Double,
    cutRate: Double,
    threshold: Double,
    lupKg: Double,
    lupPer: Double
): WatukResult {
    val size = if (maundSize > 0) maundSize else 40.0
    var m = maunds
    var k = kgs

    // Roll overflowing kgs into maunds
    if (k >= size) {
        val extra = floor(k / size)
        m += extra
        k = r2(k - extra * size)
    }

    val totalKg = r2(m * size + k)

    // Rule 1: kgs >= threshold -> maund count rounds up by 1
    val rounded = if (k >= threshold) m + 1 else m
    val maundCut = r2(rounded * cutRate)

    // Rule 2: lup cut, pro-rated per 235 maunds
    val safeLupPer = if (lupPer > 0) lupPer else 235.0
    val lup = r2(lupKg * rounded / safeLupPer)

    val finalKg = max(0.0, r2(totalKg - maundCut - lup))
    val fm = floor(finalKg / size)
    val fk = r2(finalKg - fm * size)

    return WatukResult(
        totalKg = totalKg,
        maundsPart = m,
        kgsPart = k,
        roundedMaunds = rounded,
        maundCut = maundCut,
        lupCut = lup,
        finalKg = finalKg,
        finalMaunds = fm,
        finalKgs = fk,
        roundedUp = k >= threshold
    )
}

// ---------------------------------------------------------------------------
//  FORMATTING
// ---------------------------------------------------------------------------
fun fmt(n: Double, decimals: Int = 2): String {
    if (n.isNaN() || n.isInfinite()) return "0"
    val s = String.format(Locale.US, "%.${decimals}f", n)
    return if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
}

// ---------------------------------------------------------------------------
//  PERSISTED STATE HELPER
// ---------------------------------------------------------------------------
@Composable
fun rememberPersisted(
    prefs: SharedPreferences,
    prefKey: String,
    default: String
): MutableState<String> {
    val state = rememberSaveable(key = prefKey) {
        mutableStateOf(prefs.getString(prefKey, default) ?: default)
    }
    LaunchedEffect(state.value) {
        prefs.edit().putString(prefKey, state.value).apply()
    }
    return state
}

// ---------------------------------------------------------------------------
//  ACTIVITY
// ---------------------------------------------------------------------------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(
                colorScheme = if (dark) darkColorScheme(
                    primary = Color(0xFF818CF8),
                    secondary = Color(0xFFA78BFA)
                ) else lightColorScheme(
                    primary = Color(0xFF4F46E5),
                    secondary = Color(0xFF7C3AED)
                )
            ) {
                WatukApp()
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  UI
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatukApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("watuk_settings", android.content.Context.MODE_PRIVATE)
    }

    val maunds = rememberSaveable { mutableStateOf("235") }
    val kgs = rememberSaveable { mutableStateOf("20") }

    val maundSize = rememberPersisted(prefs, "maundSize", "40")
    val cutRate = rememberPersisted(prefs, "cutRate", "1")
    val threshold = rememberPersisted(prefs, "threshold", "20")
    val lupKg = rememberPersisted(prefs, "lupKg", "50")
    val lupPer = rememberPersisted(prefs, "lupPer", "235")

    var showSettings by rememberSaveable { mutableStateOf(false) }

    val result = calculate(
        maunds = maunds.value.toDoubleOrNull() ?: 0.0,
        kgs = kgs.value.toDoubleOrNull() ?: 0.0,
        maundSize = maundSize.value.toDoubleOrNull() ?: 40.0,
        cutRate = cutRate.value.toDoubleOrNull() ?: 0.0,
        threshold = threshold.value.toDoubleOrNull() ?: 20.0,
        lupKg = lupKg.value.toDoubleOrNull() ?: 0.0,
        lupPer = lupPer.value.toDoubleOrNull() ?: 235.0
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Watuk Calculator", fontWeight = FontWeight.Bold)
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---------- INPUT CARD ----------
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Maunds", maunds.value, { maunds.value = it }, Modifier.weight(1f))
                        NumberField("Kgs", kgs.value, { kgs.value = it }, Modifier.weight(1f))
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showSettings = !showSettings }) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (showSettings) "Hide settings" else "Settings")
                        }
                    }

                    if (showSettings) {
                        SettingsRow(
                            "1 Maund = (kg)" to maundSize.value,
                            "Maund cut (kg/maund)" to cutRate.value,
                            onFirst = { maundSize.value = it },
                            onSecond = { cutRate.value = it }
                        )
                        SettingsRow(
                            "Round-up at (kgs ≥)" to threshold.value,
                            "Lup cut (kg)" to lupKg.value,
                            onFirst = { threshold.value = it },
                            onSecond = { lupKg.value = it }
                        )
                        SettingsRow(
                            "Lup per (maunds)" to lupPer.value,
                            null to "",
                            onFirst = { lupPer.value = it },
                            onSecond = {}
                        )
                    }
                }
            }

            // ---------- RESULT CARD ----------
            Card(
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF4F46E5),
                                    Color(0xFF7C3AED),
                                    Color(0xFF2563EB)
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "WATUK WEIGHT",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${fmt(result.finalMaunds, 0)} maunds ${fmt(result.finalKgs)} kg",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${fmt(result.finalKg)} kg total",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // ---------- BREAKDOWN CARD ----------
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    BreakdownRow(
                        "Jins weight",
                        "${fmt(result.totalKg)} kg",
                        "(${fmt(result.maundsPart, 0)} m + ${fmt(result.kgsPart)} kg)"
                    )
                    BreakdownRow(
                        "Maund cut",
                        "− ${fmt(result.maundCut)} kg",
                        "${fmt(maundSize.value.toDoubleOrNull() ?: 40.0)} kg × ${fmt(result.roundedMaunds, 0)} m"
                    )
                    BreakdownRow(
                        "Lup cut",
                        "− ${fmt(result.lupCut)} kg",
                        "${fmt(lupKg.value.toDoubleOrNull() ?: 0.0)} kg per ${fmt(lupPer.value.toDoubleOrNull() ?: 235.0, 0)} m"
                    )
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    BreakdownRow(
                        "Final Watuk",
                        "${fmt(result.finalKg)} kg",
                        null,
                        emphasized = true
                    )

                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (result.roundedUp)
                            "kgs (${fmt(result.kgsPart)}) ≥ ${fmt(threshold.value.toDoubleOrNull() ?: 20.0)} → count becomes ${fmt(result.roundedMaunds, 0)} maunds"
                        else
                            "kgs (${fmt(result.kgsPart)}) < ${fmt(threshold.value.toDoubleOrNull() ?: 20.0)} → count stays ${fmt(result.roundedMaunds, 0)} maunds",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  SMALL UI BUILDING BLOCKS
// ---------------------------------------------------------------------------
@Composable
fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { new ->
            if (new.isEmpty() || new.matches(Regex("^\\d*\\.?\\d*$"))) onValueChange(new)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
fun SettingsRow(
    first: Pair<String, String>,
    second: Pair<String, String>?,
    onFirst: (String) -> Unit,
    onSecond: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(first.first, first.second, onFirst, Modifier.weight(1f))
        if (second != null) {
            NumberField(second.first, second.second, onSecond, Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun BreakdownRow(
    key: String,
    value: String,
    sub: String?,
    emphasized: Boolean = false
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                key,
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (sub != null) {
                Text(
                    sub,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
        Text(
            value,
            fontSize = 14.sp,
            fontWeight = if (emphasized) FontWeight.ExtraBold else FontWeight.Bold,
            color = if (emphasized) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
        )
    }
}
