@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val repository = remember { FileRepository(context) }
    
    var rootUri by remember { mutableStateOf<Uri?>(null) }
    var activeVideoUri by remember { mutableStateOf<Uri?>(null) }

    // POPRAWIONY LAUNCHER: Dodano bezpieczne sprawdzanie flag i blok try-catch
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                // Wymagane flagi systemowe do poprawnego zapisu stałego dostępu w SAF
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or 
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
                rootUri = uri
            } catch (e: Exception) {
                e.printStackTrace()
                // Jeśli system z jakiegoś powodu odrzuci stały dostęp, 
                // i tak pozwalamy użytkownikowi przeglądać pliki w tej sesji
                rootUri = uri 
            }
        }
    }

    // Bezpieczne sprawdzanie uprawnień przy starcie aplikacji
    LaunchedEffect(Unit) {
        try {
            val persistedPermissions = context.contentResolver.persistedUriPermissions
            if (persistedPermissions.isNotEmpty()) {
                rootUri = persistedPermissions.first().uri
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    when {
        activeVideoUri != null -> {
            VideoPlayerScreen(
                fileUri = activeVideoUri!!,
                onDismiss = { activeVideoUri = null }
            )
        }
        rootUri != null -> {
            MainBrowserScreen(
                rootUri = rootUri!!,
                repository = repository,
                onVideoClick = { videoUri -> activeVideoUri = videoUri },
                onChangeFolderClick = { folderPickerLauncher.launch(null) }
            )
        }
        else -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Menedżer Plików",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    Button(onClick = { folderPickerLauncher.launch(null) }) {
                        Text("Wybierz Folder Bazowy")
                    }
                }
            }
        }
    }
}
