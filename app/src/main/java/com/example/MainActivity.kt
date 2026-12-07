package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.firebase.DataForgeRepository
import com.example.ui.DataForgeViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PreviewScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.DataForgeTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class DataForgeTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
) {
  STUDIO("Studio", Icons.Filled.Build, Icons.Outlined.Build, "nav_studio"),
  PREVIEW("Preview", Icons.Filled.TableView, Icons.Outlined.TableView, "nav_preview"),
  HISTORY("Workspace", Icons.Filled.History, Icons.Outlined.History, "nav_history"),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      DataForgeTheme {
        AppContent()
      }
    }
  }
}

@Composable
fun AppContent() {
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(
      onAuthSuccess = {
        currentUser = Firebase.auth.currentUser
      }
    )
  } else {
    key(user.uid) {
      AuthenticatedDataForgeApp(user = user)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedDataForgeApp(user: FirebaseUser) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val viewModel: DataForgeViewModel = viewModel(
    key = user.uid,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        val databaseId = app.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        DataForgeViewModel(
          repository = DataForgeRepository(db = db),
          currentUserId = user.uid,
        )
      }
    }
  )

  LaunchedEffect(user.uid) {
    val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    DataForgeRepository(db = db).ensureUserProfile(user)
  }

  val draft by viewModel.draft.collectAsStateWithLifecycle()
  val schemasState by viewModel.schemasState.collectAsStateWithLifecycle()
  val runsState by viewModel.runsState.collectAsStateWithLifecycle()
  val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

  var currentTab by rememberSaveable { mutableStateOf(DataForgeTab.STUDIO) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(statusMessage) {
    val msg = statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  if (currentTab != DataForgeTab.STUDIO) {
    BackHandler {
      currentTab = DataForgeTab.STUDIO
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isDesktopOrTablet = maxWidth >= 720.dp

    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        TopAppBar(
          title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    Icons.Default.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "DataForge",
                style = MaterialTheme.typography.titleLarge,
              )
            }
          },
          actions = {
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.padding(end = 12.dp),
            ) {
              Text(
                text = "Seed #${draft.seed}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
          ),
        )
      },
      bottomBar = {
        if (!isDesktopOrTablet) {
          NavigationBar(
            windowInsets = WindowInsets.navigationBars,
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            DataForgeTab.entries.forEach { tab ->
              val selected = currentTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag(tab.tag),
                colors = NavigationBarItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (isDesktopOrTablet) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            Spacer(modifier = Modifier.height(12.dp))
            DataForgeTab.entries.forEach { tab ->
              val selected = currentTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.tag),
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          when (currentTab) {
            DataForgeTab.STUDIO -> {
              StudioScreen(
                draft = draft,
                isWideLayout = isDesktopOrTablet,
                onApplyTemplate = viewModel::applyTemplate,
                onSchemaNameChange = viewModel::updateSchemaName,
                onSourceFormatChange = viewModel::updateSourceFormat,
                onRawDdlChange = viewModel::updateRawDdl,
                onParseSchema = viewModel::parseCurrentSchema,
                onUpdateFieldRule = viewModel::updateFieldRule,
                onSeedChange = viewModel::updateSeed,
                onRandomizeSeed = viewModel::randomizeSeed,
                onRowsPerTableChange = viewModel::updateRowsPerTable,
                onEdgeCaseRateChange = viewModel::updateEdgeCaseRate,
                onToggleSpecialChars = viewModel::toggleSpecialChars,
                onToggleLongStrings = viewModel::toggleLongStrings,
                onToggleIrregularEmails = viewModel::toggleIrregularEmails,
                onToggleNullables = viewModel::toggleNullables,
                onToggleAnonymizePii = viewModel::toggleAnonymizePii,
                onSaveSchema = viewModel::saveCurrentSchema,
                onGenerateAndOpenPreview = {
                  viewModel.generatePreview(recordToHistory = true)
                  currentTab = DataForgeTab.PREVIEW
                },
              )
            }
            DataForgeTab.PREVIEW -> {
              PreviewScreen(
                draft = draft,
                isWideLayout = isDesktopOrTablet,
                onRegeneratePreview = { viewModel.generatePreview(recordToHistory = true) },
                onSelectSnippetFormat = viewModel::setSnippetFormat,
                onExportToUri = { uri, fmt ->
                  viewModel.exportDatasetToUri(context.contentResolver, uri, fmt)
                },
                onCopiedSnippet = {
                  scope.launch {
                    snackbarHostState.showSnackbar("Copied sample output to clipboard")
                  }
                },
              )
            }
            DataForgeTab.HISTORY -> {
              HistoryScreen(
                user = user,
                schemasState = schemasState,
                runsState = runsState,
                isWideLayout = isDesktopOrTablet,
                onLoadSchema = { schema ->
                  viewModel.loadSavedSchema(schema)
                  currentTab = DataForgeTab.STUDIO
                },
                onDeleteSchema = viewModel::deleteSchema,
                onDeleteRun = viewModel::deleteRun,
                onSignOut = {
                  signOut(credentialManager = credentialManager, scope = scope)
                },
              )
            }
          }
        }
      }
    }
  }
}
