package com.lexnicholls.purephone

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.Task
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await
import android.app.Activity
import android.app.role.RoleManager
import android.widget.Toast
import com.lexnicholls.purephone.data.WhitelistEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.res.painterResource

class MainActivity : ComponentActivity() {

    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
        ::onRoleRequestResult
    )

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
        ::onPermissionsResult
    )

    private fun onRoleRequestResult(result: ActivityResult) {
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(this, "PurePhone configurada para filtrado", Toast.LENGTH_SHORT).show()
        }
    }

    private fun onPermissionsResult(permissions: Map<String, Boolean>) {
        val contactsGranted = permissions[Manifest.permission.READ_CONTACTS] ?: false
        val phoneStateGranted = permissions[Manifest.permission.READ_PHONE_STATE] ?: false
        val callLogGranted = permissions[Manifest.permission.READ_CALL_LOG] ?: false

        if (!contactsGranted || !phoneStateGranted || !callLogGranted) {
            Log.w("MainActivity", "Some critical permissions were denied")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val permissionsToRequest = mutableListOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
            ) {
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                roleRequestLauncher.launch(intent)
            }
        }

        setContent {
            val isDarkTheme = isSystemInDarkTheme()
            val colorScheme = if (isDarkTheme) {
                darkColorScheme(
                    primary = Color(0xFFBB86FC),
                    secondary = Color(0xFF03DAC6),
                    background = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E),
                    error = Color(0xFFCF6679)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF6200EE),
                    secondary = Color(0xFF03DAC6),
                    background = Color(0xFFF5F5F5),
                    surface = Color(0xFFFFFFFF),
                    error = Color(0xFFB00020)
                )
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PurePhoneApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurePhoneApp(viewModel: MainViewModel = viewModel()) {
    var selectedItem by remember { mutableIntStateOf(0) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showWhitelistDialog by remember { mutableStateOf(false) }
    val activity = LocalActivity.current

    BackHandler {
        if (selectedItem != 0) {
            selectedItem = 0
        } else {
            showExitDialog = true
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "PurePhone",
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Shield, contentDescription = null) },
                    label = { Text("Inicio") },
                    selected = selectedItem == 0,
                    onClick = { selectedItem = 0 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Block, contentDescription = null) },
                    label = { Text("Bloqueadas") },
                    selected = selectedItem == 1,
                    onClick = { selectedItem = 1 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null) },
                    label = { Text("Whitelist") },
                    selected = selectedItem == 2,
                    onClick = { selectedItem = 2 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                    label = { Text("Limpieza") },
                    selected = selectedItem == 3,
                    onClick = { selectedItem = 3 }
                )
            }
        },
        floatingActionButton = {
            if (selectedItem == 2) {
                ExtendedFloatingActionButton(
                    onClick = { showWhitelistDialog = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Nuevo") },
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding())
                .padding(bottom = innerPadding.calculateBottomPadding())
                .fillMaxSize()
                .animateContentSize()
        ) {
            when (selectedItem) {
                0 -> MainScreen(
                    viewModel = viewModel,
                    onNavigateToBlocked = { selectedItem = 1 },
                    onNavigateToWhitelist = { selectedItem = 2 }
                )
                1 -> BlockedCallsScreen(viewModel)
                2 -> WhitelistScreen(viewModel, showWhitelistDialog, { showWhitelistDialog = it })
                3 -> CleanerScreen()
            }
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Cerrar PurePhone") },
            text = { Text("¿Estás seguro de que quieres salir de la aplicación?") },
            confirmButton = {
                Button(
                    onClick = { activity?.finish() },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Salir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("Cancelar")
                }
            },
            shape = RoundedCornerShape(28.dp)
        )
    }
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onNavigateToBlocked: () -> Unit,
    onNavigateToWhitelist: () -> Unit
) {
    val isActive by viewModel.isActive.collectAsState()
    val pausedUntilTimestamp by viewModel.pausedUntilTimestamp.collectAsState()
    val allowRepeatedCalls by viewModel.allowRepeatedCalls.collectAsState()
    val blockedCount by viewModel.blockedCallsCount.collectAsState()
    val whitelistCount by viewModel.whitelistCount.collectAsState()
    val showNotifications by viewModel.showNotifications.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    
    val context = LocalContext.current
    val roleManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        context.getSystemService(RoleManager::class.java)
    } else null

    var isDefaultCallerIdApp by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            } else {
                true 
            }
        )
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            isDefaultCallerIdApp = true
            Toast.makeText(context, "PurePhone es ahora tu app de filtrado", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isDefaultCallerIdApp = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        }
    }

    var userEmail by remember { mutableStateOf<String?>(null) }
    var userName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(syncStatus) {
        syncStatus?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.resetSyncStatus()
        }
    }

    val gso = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .build()
    }
    val googleSignInClient = remember { GoogleSignIn.getClient(context, gso) }

    val authLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task: Task<GoogleSignInAccount> = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account?.idToken
            if (idToken != null) {
                val credential = GoogleAuthProvider.getCredential(idToken, null)
                FirebaseAuth.getInstance().signInWithCredential(credential)
                    .addOnCompleteListener { authTask ->
                        if (authTask.isSuccessful) {
                            val user = authTask.result.user
                            userEmail = user?.email
                            userName = user?.displayName
                        }
                    }
            }
        } catch (_: ApiException) {}
    }

    LaunchedEffect(userEmail) {
        if (userEmail == null) {
            FirebaseAuth.getInstance().currentUser?.let {
                userEmail = it.email
                userName = it.displayName
            }
        }
        userEmail?.let { viewModel.syncContacts(it, userName) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        StatusCard(
            isActive = isActive,
            pausedUntilTimestamp = pausedUntilTimestamp,
            onToggle = { nuevoEstado -> viewModel.setIsActive(nuevoEstado) },
            onSetPauseDuration = { minutes -> viewModel.setPauseDuration(minutes) },
            onResumeProtectionNow = { viewModel.resumeProtectionNow() }
        )

        if (!isDefaultCallerIdApp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(12.dp))
                        Text("Acción Requerida", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Debe ser la app predeterminada para filtrar llamadas de spam.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val intent = roleManager?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                            intent?.let { roleLauncher.launch(it) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Configurar Ahora")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StatCard("Bloqueos", blockedCount.toString(), Icons.Default.Block, Modifier.weight(1f)) {
                onNavigateToBlocked()
            }
            StatCard("Seguros", whitelistCount.toString(), Icons.Default.CheckCircle, Modifier.weight(1f)) {
                onNavigateToWhitelist()
            }
        }

        if (userEmail == null) {
            OutlinedButton(
                onClick = { authLauncher.launch(googleSignInClient.signInIntent) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Icon(Icons.Default.AccountCircle, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text("Vincular cuenta de Google")
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.padding(8.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cuenta Activa", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(userEmail!!, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = {
                        googleSignInClient.signOut().addOnCompleteListener {
                            FirebaseAuth.getInstance().signOut()
                            userEmail = null
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Preferencias", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            SettingSwitch("Notificaciones", "Aviso visual de bloqueos", showNotifications) {
                viewModel.setShowNotifications(it)
            }
            SettingSwitch("Permitir llamadas repetidas", "Deja pasar si insisten en menos de 5 min", allowRepeatedCalls) {
                viewModel.setAllowRepeatedCalls(it)
            }
            if (userEmail != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { viewModel.syncContacts(userEmail!!, userName) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sincronización", fontWeight = FontWeight.Medium)
                        Text("Actualizar contactos en la nube", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusCard(
    isActive: Boolean,
    pausedUntilTimestamp: Long,
    onToggle: (Boolean) -> Unit,
    onSetPauseDuration: (Long) -> Unit,
    onResumeProtectionNow: () -> Unit
) {
    var showPauseSheet by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val isTemporarilyPaused = pausedUntilTimestamp > now

    val containerColor by animateColorAsState(
        targetValue = when {
            isTemporarilyPaused -> MaterialTheme.colorScheme.tertiaryContainer
            isActive -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.errorContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessLow)
    )

    val contentColor = when {
        isTemporarilyPaused -> MaterialTheme.colorScheme.onTertiaryContainer
        isActive -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                color = contentColor.copy(alpha = 0.1f)
            ) {
                Icon(
                    painter = painterResource(
                        id = when {
                            isTemporarilyPaused -> R.drawable.shield_24
                            isActive -> R.drawable.shield_lock_24
                            else -> R.drawable.shield_24
                        }
                    ),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .padding(18.dp)
                        .fillMaxSize()
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = when {
                        isTemporarilyPaused -> "ESPERANDO LLAMADA"
                        isActive -> "PROTECCIÓN ACTIVA"
                        else -> "PROTECCIÓN PAUSADA"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = contentColor,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        isTemporarilyPaused -> "Reactivación a las ${timeFormat.format(Date(pausedUntilTimestamp))}"
                        isActive -> "Tu línea está siendo protegida"
                        else -> "El filtrado de llamadas está apagado"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )
            }

            if (isTemporarilyPaused) {
                Button(
                    onClick = onResumeProtectionNow,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = contentColor,
                        contentColor = containerColor
                    )
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Reanudar ahora", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isActive) {
                        OutlinedButton(
                            onClick = { showPauseSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, contentColor.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pausar temporalmente", fontSize = 13.sp)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Switch(
                        checked = isActive,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = contentColor.copy(alpha = 0.5f)
                        )
                    )
                }
            }
        }
    }

    if (showPauseSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPauseSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp, start = 24.dp, end = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Esperando llamada (Pausa temporal)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Selecciona por cuánto tiempo deseas pausar el bloqueo automático para recibir llamadas:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                ListItem(
                    headlineContent = { Text("30 minutos", fontWeight = FontWeight.SemiBold) },
                    leadingContent = { Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                        onSetPauseDuration(30L)
                        showPauseSheet = false
                    }
                )
                ListItem(
                    headlineContent = { Text("1 hora", fontWeight = FontWeight.SemiBold) },
                    leadingContent = { Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                        onSetPauseDuration(60L)
                        showPauseSheet = false
                    }
                )
                ListItem(
                    headlineContent = { Text("2 horas", fontWeight = FontWeight.SemiBold) },
                    leadingContent = { Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                        onSetPauseDuration(120L)
                        showPauseSheet = false
                    }
                )
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp).size(20.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun BlockedCallsScreen(viewModel: MainViewModel) {
    val logs by viewModel.blockedCallsLog.collectAsState()
    val dateFormat = remember { SimpleDateFormat("HH:mm - dd MMM", Locale.getDefault()) }
    var expandedIndex by remember { mutableIntStateOf(-1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Historial Reciente", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        
        if (logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No hay bloqueos recientes", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            logs.forEachIndexed { index, log ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                        .clickable { expandedIndex = if (expandedIndex == index) -1 else index },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f)) {
                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.padding(8.dp).size(18.dp), tint = MaterialTheme.colorScheme.error)
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.phoneNumber, fontWeight = FontWeight.Bold)
                                Text(dateFormat.format(Date(log.timestamp)), style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        AnimatedVisibility(visible = expandedIndex == index) {
                            Column {
                                Spacer(Modifier.height(16.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { viewModel.deleteBlockedCall(log) }) {
                                        Text("Eliminar", color = MaterialTheme.colorScheme.error)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = { viewModel.moveToWhitelist(log) },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Confiar")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhitelistScreen(
    viewModel: MainViewModel,
    showWhitelistDialog: Boolean,
    onShowWhitelistDialogChange: (Boolean) -> Unit
) {
    val whitelist by viewModel.whitelist.collectAsState()
    var selectedEntityForAction by remember { mutableStateOf<WhitelistEntity?>(null) }
    val sheetState = rememberModalBottomSheetState()
    var showBottomSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Números Permitidos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        if (whitelist.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Tu lista blanca está vacía", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            whitelist.forEach { entity ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { 
                            selectedEntityForAction = entity
                            showBottomSheet = true
                        },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)) {
                            Icon(Icons.Default.Person, null, modifier = Modifier.padding(8.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            if (!entity.name.isNullOrBlank()) {
                                Text(entity.name, fontWeight = FontWeight.Bold)
                                Text(entity.phoneNumber, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            } else {
                                Text(entity.phoneNumber, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBottomSheet && selectedEntityForAction != null) {
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp, start = 24.dp, end = 24.dp)
            ) {
                Text(
                    text = selectedEntityForAction?.name ?: selectedEntityForAction?.phoneNumber ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (!selectedEntityForAction?.name.isNullOrBlank()) {
                    Text(
                        text = selectedEntityForAction!!.phoneNumber,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                ListItem(
                    headlineContent = { Text("Eliminar de la lista blanca", color = MaterialTheme.colorScheme.error) },
                    leadingContent = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clickable {
                        viewModel.removeFromWhitelist(selectedEntityForAction!!)
                        showBottomSheet = false
                    }
                )
            }
        }
    }

    if (showWhitelistDialog) {
        AddWhitelistDialog(
            onDismiss = { onShowWhitelistDialogChange(false) },
            onConfirm = { number, name ->
                viewModel.addToWhitelist(number, name)
                onShowWhitelistDialogChange(false)
            }
        )
    }
}

@Composable
fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AddWhitelistDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var number by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar a Lista Blanca", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = number, 
                    onValueChange = { number = it }, 
                    label = { Text("Número de teléfono") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name, 
                    onValueChange = { name = it }, 
                    label = { Text("Nombre (Opcional)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (number.isNotBlank()) onConfirm(number, name) },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
        shape = RoundedCornerShape(28.dp)
    )
}
