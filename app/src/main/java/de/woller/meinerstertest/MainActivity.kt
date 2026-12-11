package de.woller.meinerstertest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.woller.meinerstertest.ui.theme.MeinErsterTestTheme
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MeinErsterTestTheme {
                MainScreen()
            }
        }
    }
}

/** Motivierende Sprüche auf Deutsch. */
private val SPRUECHE = listOf(
    "Du schaffst das – Schritt für Schritt!",
    "Jeder Tag ist eine neue Chance.",
    "Glaub an dich, dann ist alles möglich.",
    "Kleine Fortschritte sind auch Fortschritte.",
    "Heute ist ein guter Tag, um Großes zu beginnen.",
    "Mut ist, es trotzdem zu versuchen.",
    "Du bist stärker, als du denkst.",
    "Lächle – es steht dir gut!",
    "Wer aufgibt, hat schon verloren. Also weiter!",
    "Aus Fehlern wird man klug.",
    "Bleib neugierig und probier Neues aus.",
    "Dein Einsatz lohnt sich!",
)

/** Erzeugt eine zufällige, angenehme Pastellfarbe. */
private fun zufallsFarbe(): Color = Color.hsv(
    hue = Random.nextFloat() * 360f,
    saturation = 0.35f + Random.nextFloat() * 0.3f,
    value = 0.85f + Random.nextFloat() * 0.15f,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    var zaehler by rememberSaveable { mutableIntStateOf(0) }
    var kartenFarbeArgb by rememberSaveable { mutableIntStateOf(Color(0xFFE8DEF8).toArgb()) }
    var spruch by rememberSaveable { mutableStateOf("Tippe auf „Zufallsfarbe & Gruß“!") }
    var eigenerText by rememberSaveable { mutableStateOf("") }

    // Sanfter Farbübergang der Karte
    val kartenFarbe by animateColorAsState(
        targetValue = Color(kartenFarbeArgb),
        animationSpec = tween(durationMillis = 800),
        label = "kartenFarbe",
    )
    // Auf hellen Farben dunkle Schrift, auf dunklen helle Schrift
    val textFarbe = if (kartenFarbe.luminance() > 0.5f) Color(0xFF1C1B1F) else Color.White

    Scaffold(
        topBar = { TopAppBar(title = { Text("Mein erster Test") }) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1 + 2: Karte mit Zähler und Spruch
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = kartenFarbe,
                    contentColor = textFarbe,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Zähler", style = MaterialTheme.typography.titleMedium)
                    AnimatedContent(
                        targetState = zaehler,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "zaehler",
                    ) { wert ->
                        Text(
                            text = wert.toString(),
                            fontSize = 96.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    AnimatedContent(
                        targetState = spruch,
                        transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(300)) },
                        label = "spruch",
                    ) { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Button(onClick = { zaehler-- }, modifier = Modifier.weight(1f)) { Text("-1") }
                Button(onClick = { zaehler++ }, modifier = Modifier.weight(1f)) { Text("+1") }
            }
            OutlinedButton(onClick = { zaehler = 0 }, modifier = Modifier.fillMaxWidth()) {
                Text("Zurücksetzen")
            }

            FilledTonalButton(
                onClick = {
                    kartenFarbeArgb = zufallsFarbe().toArgb()
                    spruch = SPRUECHE.filter { it != spruch }.random()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Zufallsfarbe & Gruß")
            }

            // 3: Textfeld mit Live-Vorschau
            OutlinedTextField(
                value = eigenerText,
                onValueChange = { eigenerText = it },
                label = { Text("Dein Text") },
                placeholder = { Text("Schreib etwas …") },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (eigenerText.isBlank()) "Vorschau erscheint hier" else "Vorschau: $eigenerText",
                style = MaterialTheme.typography.bodyLarge,
                color = if (eigenerText.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    MeinErsterTestTheme(dynamicColor = false) {
        MainScreen()
    }
}
