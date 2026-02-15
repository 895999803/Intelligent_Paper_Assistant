package com.example.agentapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.agentapp.ui.screens.ArxivSearchScreen
import com.example.agentapp.ui.screens.ImportScreen
import com.example.agentapp.ui.screens.PaperDetailScreen
import com.example.agentapp.ui.screens.PapersScreen
import com.example.agentapp.ui.screens.QAScreen
import com.example.agentapp.ui.screens.SettingsScreen
import com.example.agentapp.ui.theme.AgentAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AgentAppTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    AgentAppNavigation(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

/**
 * 应用导航
 */
@Composable
fun AgentAppNavigation(modifier: Modifier = Modifier) {
    var currentScreen by remember { mutableStateOf("papers") }
    var selectedPaperId by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    
    when (currentScreen) {
        "papers" -> {
            PapersScreen(
                onPaperClick = { paperId ->
                    selectedPaperId = paperId
                    currentScreen = "paperDetail"
                },
                onImportClick = {
                    currentScreen = "import"
                },
                onSettingsClick = {
                    currentScreen = "settings"
                },
                onSearchClick = { query ->
                    searchQuery = query
                    currentScreen = "arxivSearch"
                }
            )
        }
        
        "settings" -> {
            SettingsScreen(
                onBackClick = {
                    currentScreen = "papers"
                }
            )
        }
        
        "import" -> {
            ImportScreen(
                onBackClick = {
                    currentScreen = "papers"
                },
                onArxivClick = {
                    currentScreen = "arxivSearch"
                },
                onLocalClick = {
                    currentScreen = "papers"
                }
            )
        }
        
        "arxivSearch" -> {
            ArxivSearchScreen(
                initialQuery = searchQuery,
                onBackClick = {
                    currentScreen = "import"
                },
                onPaperImported = {
                    currentScreen = "papers"
                }
            )
        }
        
        "paperDetail" -> {
            PaperDetailScreen(
                paperId = selectedPaperId,
                onBackClick = {
                    currentScreen = "papers"
                },
                onQAClick = {
                    currentScreen = "qa"
                }
            )
        }
        
        "qa" -> {
            QAScreen(
                paperId = selectedPaperId,
                onBackClick = {
                    currentScreen = "paperDetail"
                }
            )
        }
    }
}
