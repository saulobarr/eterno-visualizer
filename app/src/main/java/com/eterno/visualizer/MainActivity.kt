
package com.eterno.visualizer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF0B0B11)
private val Surface = Color(0xFF181821)
private val Accent = Color(0xFF9B6DFF)
private val Muted = Color(0xFFAAAAB8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                EternoApp()
            }
        }
    }
}

@Composable
fun EternoApp() {
    var selectedTab by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Spacer(Modifier.height(22.dp))

            Text(
                text = "ETERNO",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp
            )

            Text(
                text = "VISUALIZER",
                color = Accent,
                fontSize = 12.sp,
                letterSpacing = 5.sp
            )

            Spacer(Modifier.height(38.dp))

            Text(
                text = "Sua criatividade começa aqui.",
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 32.sp
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Transforme suas músicas em experiências visuais.",
                color = Muted,
                fontSize = 14.sp,
                lineHeight = 21.sp
            )

            Spacer(Modifier.height(30.dp))

            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent
                )
            ) {
                Text(
                    "＋  Criar novo projeto",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(Modifier.height(38.dp))

            Text(
                text = "Ferramentas",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(16.dp))

            ToolCard(
                symbol = "◉",
                title = "Music Visualizer",
                description = "Crie espectros e animações musicais."
            )

            Spacer(Modifier.height(12.dp))

            ToolCard(
                symbol = "♫",
                title = "Lyrics Studio",
                description = "Crie vídeos com letras sincronizadas."
            )

            Spacer(Modifier.height(12.dp))

            ToolCard(
                symbol = "▣",
                title = "Meus projetos",
                description = "Acesse suas futuras criações."
            )

            Spacer(Modifier.height(32.dp))

            Text(
                text = "ETERNO VISUALIZER  •  v0.2.0",
                color = Muted,
                fontSize = 11.sp,
                letterSpacing = 1.sp
            )
        }

        NavigationBar(
            containerColor = Surface,
            contentColor = Color.White
        ) {
            listOf("Início", "Projetos", "Ajustes")
                .forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Text(
                                when (index) {
                                    0 -> "⌂"
                                    1 -> "▣"
                                    else -> "⚙"
                                },
                                fontSize = 22.sp
                            )
                        },
                        label = { Text(title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Accent,
                            selectedTextColor = Accent,
                            indicatorColor = Color(0xFF302445),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
        }
    }
}

@Composable
fun ToolCard(
    symbol: String,
    title: String,
    description: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Surface
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(
                        Color(0xFF302445),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    symbol,
                    color = Accent,
                    fontSize = 26.sp
                )
            }

            Spacer(Modifier.width(16.dp))

            Column {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(Modifier.height(5.dp))

                Text(
                    description,
                    color = Muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}
