@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitmanager.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.gitmanager.app.data.remote.Repo
import com.gitmanager.app.domain.TestResult

// ============================================================ إعداد الحساب (PAT)
@Composable
fun SetupScreen(nav: NavHostController, vm: AuthViewModel = hiltViewModel()) {
    val ctx = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    val res = vm.result
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("تسجيل الدخول إلى GitHub") },
            navigationIcon = { if (nav.previousBackStackEntry != null) BackBtn(nav) }
        )
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("كيف تنشئ Personal Access Token؟", style = MaterialTheme.typography.titleMedium)
                        listOf(
                            "افتح صفحة التوكنات في GitHub (الزر بالأسفل).",
                            "اختر Generate new token ثم Tokens (classic).",
                            "فعّل الصلاحيات المطلوبة (موضحة أدناه).",
                            "اضغط Generate token وانسخ التوكن فوراً — يظهر مرة واحدة فقط.",
                            "الصقه هنا واضغط «اختبار الاتصال» قبل الحفظ."
                        ).forEachIndexed { i, s -> Text("${i + 1}. $s") }
                        Text("الصلاحيات المطلوبة:", fontWeight = FontWeight.Bold)
                        Text("• repo — كامل (قراءة وكتابة وحذف)\n• delete_repo — لحذف المستودعات\n• workflow — لتعديل ملفات CI")
                        Button(onClick = {
                            ctx.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/settings/tokens/new?scopes=repo,delete_repo,workflow&description=GitManager")
                                )
                            )
                        }) { Text("فتح صفحة إنشاء التوكن") }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = vm.token,
                    onValueChange = { vm.token = it.trim(); vm.resetResult() },
                    label = { Text("التوكن (ghp_… أو github_pat_…)") },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton({ visible = !visible }) { Icon(Icons.Default.Visibility, "إظهار") } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Button(
                    onClick = { vm.test() },
                    enabled = vm.token.length > 10 && !vm.loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (vm.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("اختبار الاتصال")
                }
            }
            vm.error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error) } }
            if (res != null) {
                item { TestResultCard(res) }
                item {
                    Button(
                        onClick = {
                            vm.save { nav.navigate("repos") { popUpTo(nav.graph.id) { inclusive = true } } }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ والدخول") }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun TestResultCard(r: TestResult) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("✓ تم الاتصال بنجاح كـ ${r.user.login}", fontWeight = FontWeight.Bold)
            if (r.scopes == null) {
                Text(
                    "توكن دقيق (Fine-grained): لا يمكن قراءة الصلاحيات تلقائياً. تأكد من منح Contents وPull requests وIssues وAdministration صلاحية قراءة وكتابة.",
                    color = MaterialTheme.colorScheme.tertiary
                )
            } else {
                com.gitmanager.app.data.repository.GitHubRepository.REQUIRED_SCOPES.forEach { s ->
                    val ok = s in r.scopes
                    Text((if (ok) "✓ " else "✗ ") + s, color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
                if (r.missing.isNotEmpty()) {
                    Text(
                        "ينقص التوكن الصلاحيات: ${r.missing.joinToString("، ")} — بعض الميزات لن تعمل. يمكنك تعديل التوكن على GitHub أو إنشاء توكن جديد.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

// ============================================================ الحسابات
@Composable
fun AccountsScreen(nav: NavHostController, vm: AuthViewModel = hiltViewModel()) {
    val accounts by vm.accounts.collectAsState()
    val active by vm.active.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }
    Scaffold(topBar = { TopAppBar(title = { Text("الحسابات") }, navigationIcon = { BackBtn(nav) }) }) { pad ->
        LazyColumn(Modifier.padding(pad)) {
            items(accounts, key = { it.login }) { a ->
                ListItem(
                    headlineContent = { Text(a.login) },
                    supportingContent = { Text(a.name ?: "") },
                    leadingContent = {
                        AsyncImage(a.avatarUrl, null, Modifier.size(40.dp).clip(CircleShape))
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (a.login == active) Icon(Icons.Default.Check, "نشط", tint = MaterialTheme.colorScheme.primary)
                            IconButton({
                                vm.remove(a.login)
                                if (accounts.size <= 1) nav.navigate("setup") { popUpTo(nav.graph.id) { inclusive = true } }
                            }) { Icon(Icons.Default.Delete, "حذف الحساب") }
                        }
                    },
                    modifier = Modifier.clickable {
                        vm.switchTo(a.login)
                        nav.navigate("repos") { popUpTo("repos") { inclusive = true } }
                    }
                )
                HorizontalDivider()
            }
            item {
                TextButton(onClick = { nav.navigate("setup") }, Modifier.padding(8.dp)) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("إضافة حساب")
                }
            }
            item {
                TextButton(
                    onClick = { confirmLogout = true },
                    Modifier.padding(horizontal = 8.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.PowerSettingsNew, null); Spacer(Modifier.width(8.dp)); Text("تسجيل خروج ومسح كل البيانات المحلية")
                }
            }
        }
    }
    if (confirmLogout) ConfirmDialog(
        "تسجيل الخروج", "سيتم حذف كل الحسابات والتوكنات والمسودات ومهام الرفع من هذا الجهاز.", "تسجيل الخروج",
        onConfirm = {
            confirmLogout = false
            vm.logoutAll { nav.navigate("setup") { popUpTo(nav.graph.id) { inclusive = true } } }
        },
        onDismiss = { confirmLogout = false }
    )
}

// ============================================================ قائمة المستودعات
@Composable
fun ReposScreen(nav: NavHostController, vm: ReposViewModel = hiltViewModel()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.account?.login ?: "المستودعات") },
                actions = {
                    IconButton({ vm.load() }) { Icon(Icons.Default.Refresh, "تحديث") }
                    IconButton({ nav.navigate("accounts") }) { Icon(Icons.Default.AccountCircle, "الحسابات") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton({ nav.navigate("create_repo") }) { Icon(Icons.Default.Add, "مستودع جديد") }
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(
                value = vm.query, onValueChange = { vm.query = it },
                placeholder = { Text("بحث في المستودعات") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            )
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReposViewModel.FILTERS.forEach { f ->
                    FilterChip(selected = vm.filter == f, onClick = { vm.changeFilter(f) }, label = { Text(f) })
                }
            }
            when {
                vm.loading && vm.repos.isEmpty() -> Loading()
                vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
                vm.filtered.isEmpty() -> Hint("لا توجد مستودعات")
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(vm.filtered, key = { it.id }) { r -> RepoCard(r) { nav.navigate("repo/${r.owner.login}/${r.name}") } }
                }
            }
        }
    }
}

@Composable
private fun RepoCard(r: Repo, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (r.isPrivate) Icons.Default.Lock else Icons.Default.Public, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(r.fullName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                if (r.archived) AssistChip(onClick = {}, label = { Text("مؤرشف") })
            }
            if (!r.description.isNullOrBlank()) Text(r.description, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                r.language?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                Text("★ ${r.stars}", style = MaterialTheme.typography.labelMedium)
                Text("⑂ ${r.forks}", style = MaterialTheme.typography.labelMedium)
                Text("● ${r.openIssues}", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// ============================================================ إنشاء مستودع
@Composable
fun CreateRepoScreen(nav: NavHostController, vm: CreateRepoViewModel = hiltViewModel()) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var priv by remember { mutableStateOf(true) }
    var readme by remember { mutableStateOf(true) }
    var gi by remember { mutableStateOf("بدون") }
    var lic by remember { mutableStateOf("بدون") }
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    val gitignores = listOf("بدون", "Android", "Kotlin", "Java", "Python", "Node", "Gradle", "C++", "Go", "Rust")
    val licenses = listOf("بدون", "mit", "apache-2.0", "gpl-3.0", "bsd-3-clause", "unlicense")
    Scaffold(
        topBar = { TopAppBar(title = { Text("مستودع جديد") }, navigationIcon = { BackBtn(nav) }) },
        snackbarHost = { SnackbarHost(snack) }
    ) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(name, { name = it }, label = { Text("اسم المستودع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(desc, { desc = it }, label = { Text("الوصف (اختياري)") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("خاص (Private)", Modifier.weight(1f)); Switch(priv, { priv = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("إضافة README", Modifier.weight(1f)); Switch(readme, { readme = it })
            }
            Dropdown(".gitignore", gi, gitignores, { gi = it })
            Dropdown("الرخصة (License)", lic, licenses, { lic = it })
            Button(
                onClick = {
                    vm.create(name, desc, priv, readme, gi.takeIf { it != "بدون" }, lic.takeIf { it != "بدون" }) { r ->
                        nav.navigate("repo/${r.owner.login}/${r.name}") { popUpTo("repos") }
                    }
                },
                enabled = name.isNotBlank() && !vm.busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (vm.busy) "جارٍ الإنشاء…" else "إنشاء") }
        }
    }
}

// ============================================================ شاشة المستودع (تبويبات)
@Composable
fun RepoScreen(nav: NavHostController, vm: RepoViewModel = hiltViewModel()) {
    val tabs = listOf("الملفات", "الفروع", "السجل", "Pull Requests", "Issues", "نظرة عامة")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var branchMenu by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("${vm.owner}/${vm.repoName}", maxLines = 1) },
            navigationIcon = { BackBtn(nav) },
            actions = {
                Box {
                    TextButton(onClick = { branchMenu = true }) {
                        Icon(Icons.Default.AccountTree, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(vm.branch.ifEmpty { "…" }, maxLines = 1)
                    }
                    DropdownMenu(expanded = branchMenu, onDismissRequest = { branchMenu = false }) {
                        vm.branches.forEach { b ->
                            DropdownMenuItem(text = { Text(b.name) }, onClick = { vm.branch = b.name; branchMenu = false })
                        }
                    }
                }
            }
        )
    }) { pad ->
        Column(Modifier.padding(pad)) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            val info = vm.info
            when {
                info == null && vm.loading -> Loading()
                info == null -> ErrorBox(vm.error ?: "تعذر تحميل المستودع") { vm.refresh() }
                else -> {
                    val canWrite = info.permissions?.push ?: true
                    when (tab) {
                        0 -> FilesTab(nav, vm.owner, vm.repoName, vm.branch, canWrite)
                        1 -> BranchesTab(nav, vm, canWrite)
                        2 -> CommitsList(nav, vm.owner, vm.repoName, vm.branch, "")
                        3 -> PullsTab(nav, vm.owner, vm.repoName, canWrite)
                        4 -> IssuesTab(nav, vm.owner, vm.repoName, canWrite)
                        else -> InfoTab(nav, vm)
                    }
                }
            }
        }
    }
}

// ============================================================ نظرة عامة + إعدادات
@Composable
private fun InfoTab(nav: NavHostController, vm: RepoViewModel) {
    val info = vm.info ?: return
    var desc by remember(info.id, info.description) { mutableStateOf(info.description ?: "") }
    var priv by remember(info.id, info.isPrivate) { mutableStateOf(info.isPrivate) }
    var archived by remember(info.id, info.archived) { mutableStateOf(info.archived) }
    var showDelete by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text("★ ${info.stars}") })
                AssistChip(onClick = {}, label = { Text("⑂ ${info.forks}") })
                AssistChip(onClick = {}, label = { Text("Issues ${info.openIssues}") })
            }
            val total = vm.languages.values.sum().toFloat()
            if (total > 0) {
                Text("اللغات", style = MaterialTheme.typography.titleMedium)
                vm.languages.entries.sortedByDescending { it.value }.take(8).forEach { (lang, bytes) ->
                    val frac = bytes / total
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(lang, Modifier.width(96.dp), maxLines = 1)
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.weight(1f))
                        Text(String.format(" %.1f%%", frac * 100))
                    }
                }
            }
            HorizontalDivider()
            Text("إعدادات المستودع", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(desc, { desc = it }, label = { Text("الوصف") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) { Text("خاص", Modifier.weight(1f)); Switch(priv, { priv = it }) }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("مؤرشف (للقراءة فقط)", Modifier.weight(1f)); Switch(archived, { archived = it }) }
            Button({ vm.saveSettings(desc, priv, archived) }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("حفظ الإعدادات") }
            HorizontalDivider()
            OutlinedButton(
                onClick = { showDelete = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) { Icon(Icons.Default.Delete, null); Spacer(Modifier.width(8.dp)); Text("حذف المستودع") }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
    if (showDelete) {
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("حذف المستودع نهائياً") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("لا يمكن التراجع. للتأكيد اكتب اسم المستودع بالضبط:")
                    Text(vm.repoName, fontWeight = FontWeight.Bold)
                    OutlinedTextField(typed, { typed = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        vm.delete { nav.navigate("repos") { popUpTo("repos") { inclusive = true } } }
                    },
                    enabled = typed == vm.repoName,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف") }
            },
            dismissButton = { TextButton({ showDelete = false }) { Text("إلغاء") } }
        )
    }
}
