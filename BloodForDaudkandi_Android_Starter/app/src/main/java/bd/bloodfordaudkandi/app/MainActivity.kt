package bd.bloodfordaudkandi.app

import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val BloodRed = Color(0xFFC62828)
private val DarkRed = Color(0xFF8E0000)
private val Navy = Color(0xFF0D1B54)
private val SoftPink = Color(0xFFFFF5F5)
private val HeaderBrush = Brush.verticalGradient(listOf(DarkRed, BloodRed))
private val BloodColors = lightColorScheme(
    primary = BloodRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = DarkRed,
    secondaryContainer = Color(0xFFFFDAD6),
    onSecondaryContainer = DarkRed,
    background = SoftPink,
    surface = Color.White,
    surfaceVariant = Color(0xFFFFEDEC),
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White
)

data class Donor(
    val id: String = "",
    val name: String = "",
    val phone: String = "",
    val bloodGroup: String = "A+",
    val area: String = "",
    val lastDonation: String = "",
    val active: Boolean = true
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)
        setContent { BloodApp() }
    }
}

@Composable
fun BloodApp() {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }
    var donors by remember { mutableStateOf<List<Donor>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Donor?>(null) }
    val scope = rememberCoroutineScope()

    DisposableEffect(user?.uid) {
        val registration = if (user == null) null else {
        loading = true
        db.collection("donors").orderBy("name", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, e ->
                loading = false
                if (e != null) error = e.localizedMessage ?: "তথ্য লোড করা যায়নি"
                else donors = snap?.documents?.map { d ->
                    Donor(
                        id = d.id,
                        name = d.getString("name") ?: "",
                        phone = d.getString("phone") ?: "",
                        bloodGroup = d.getString("bloodGroup") ?: "A+",
                        area = d.getString("area") ?: "",
                        lastDonation = d.getString("lastDonation") ?: "",
                        active = d.getBoolean("active") ?: true
                    )
                } ?: emptyList()
            }
        }
        onDispose { registration?.remove() }
    }

    MaterialTheme(colorScheme = BloodColors) {
        if (user == null) {
            LoginScreen(
                onLogin = { email, password ->
                    scope.launch {
                        loading = true
                        try {
                            auth.signInWithEmailAndPassword(email.trim(), password).await()
                            user = auth.currentUser
                            error = ""
                        } catch (e: Exception) { error = e.localizedMessage ?: "লগইন ব্যর্থ হয়েছে" }
                        loading = false
                    }
                },
                loading = loading,
                error = error
            )
        } else {
            DonorScreen(
                donors = donors,
                error = error,
                loading = loading,
                onAdd = { editing = null; showForm = true },
                onEdit = { editing = it; showForm = true },
                onDelete = { donor ->
                    scope.launch {
                        try { db.collection("donors").document(donor.id).delete().await() }
                        catch (e: Exception) { error = e.localizedMessage ?: "মুছতে সমস্যা হয়েছে" }
                    }
                },
                onLogout = { auth.signOut(); user = null; donors = emptyList(); error = ""; showForm = false }
            )
            if (showForm) {
                DonorForm(
                    initial = editing,
                    onDismiss = { showForm = false },
                    onSave = { donor ->
                        scope.launch {
                            try {
                                val data = mapOf(
                                    "name" to donor.name.trim(),
                                    "phone" to donor.phone.trim(),
                                    "bloodGroup" to donor.bloodGroup,
                                    "area" to donor.area.trim(),
                                    "lastDonation" to donor.lastDonation.trim(),
                                    "active" to donor.active
                                )
                                if (donor.id.isBlank()) db.collection("donors").add(data).await()
                                else db.collection("donors").document(donor.id).set(data).await()
                                showForm = false
                            } catch (e: Exception) { error = e.localizedMessage ?: "সংরক্ষণ করা যায়নি" }
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun LoginScreen(onLogin: (String, String) -> Unit, loading: Boolean, error: String) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(HeaderBrush).systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Image(painterResource(R.drawable.logo), contentDescription = "Blood for Daudkandi", modifier = Modifier.size(200.dp))
        Spacer(Modifier.height(24.dp))
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("অ্যাডমিন লগইন", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it }, label = { Text("ইমেইল") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                    leadingIcon = { Icon(Icons.Default.Email, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, label = { Text("পাসওয়ার্ড") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                    leadingIcon = { Icon(Icons.Default.Lock, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "পাসওয়ার্ড দেখুন বা লুকান")
                        }
                    },
                    modifier = Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                Button(onClick = { onLogin(email, password) }, enabled = !loading && email.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (loading) "অপেক্ষা করুন..." else "লগইন", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun DonorScreen(
    donors: List<Donor>, error: String, loading: Boolean,
    onAdd: () -> Unit, onEdit: (Donor) -> Unit, onDelete: (Donor) -> Unit, onLogout: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("সব") }
    val groups = listOf("সব", "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")
    val filtered = donors.filter {
        (group == "সব" || it.bloodGroup == group) &&
        (search.isBlank() || it.name.contains(search, true) || it.area.contains(search, true) || it.phone.contains(search))
    }
    var pendingDelete by remember { mutableStateOf<Donor?>(null) }

    pendingDelete?.let { donor ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("ডোনার মুছবেন?") },
            text = { Text("${donor.name} (${donor.phone}) এর তথ্য স্থায়ীভাবে মুছে যাবে।") },
            confirmButton = { TextButton(onClick = { pendingDelete = null; onDelete(donor) }) { Text("মুছুন") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("বাতিল") } }
        )
    }

    Scaffold(
        containerColor = SoftPink,
        topBar = {
            Row(
                Modifier.fillMaxWidth().background(HeaderBrush).statusBarsPadding().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(56.dp).background(Color.White, CircleShape).padding(6.dp)) {
                    Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Blood for Daudkandi", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("রক্ত দিন, জীবন বাঁচান", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = onLogout) { Icon(Icons.Default.ExitToApp, contentDescription = "লগআউট", tint = Color.White) }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("নতুন ডোনার") },
                containerColor = BloodRed, contentColor = Color.White
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard("মোট ডোনার", donors.size, Icons.Default.Person, Modifier.weight(1f))
                    StatCard("সক্রিয় ডোনার", donors.count { it.active }, Icons.Default.Favorite, Modifier.weight(1f))
                }
            }
            item {
                OutlinedTextField(search, { search = it }, placeholder = { Text("নাম, এলাকা বা মোবাইল খুঁজুন") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                    modifier = Modifier.fillMaxWidth())
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEach { g ->
                        FilterChip(selected = group == g, onClick = { group = g }, label = { Text(g, fontWeight = FontWeight.Bold) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(containerColor = Color.White, selectedContainerColor = BloodRed, selectedLabelColor = Color.White))
                    }
                }
            }
            if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error) }
            if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (!loading && filtered.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Bloodtype, null, tint = BloodRed, modifier = Modifier.size(72.dp))
                    Text("কোনো ডোনার পাওয়া যায়নি", color = Navy)
                }
            }
            items(filtered, key = { it.id }) { donor ->
                DonorCard(donor, onEdit = { onEdit(donor) }, onDelete = { pendingDelete = donor })
            }
        }
    }
}

@Composable
private fun StatCard(label: String, count: Int, icon: ImageVector, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(3.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = BloodRed, modifier = Modifier.size(32.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text("$count", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Navy)
                Text(label, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DonorCard(donor: Donor, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(3.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(HeaderBrush, CircleShape), contentAlignment = Alignment.Center) {
                    Text(donor.bloodGroup, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(donor.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                    Text(donor.phone, style = MaterialTheme.typography.bodyLarge)
                    if (!donor.active) Text("নিষ্ক্রিয়", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                }
                FilledTonalButton(onClick = {
                    copyToClipboard(context, "ডোনারের তথ্য", "নাম: ${donor.name}\nরক্তের গ্রুপ: ${donor.bloodGroup}\nমোবাইল: ${donor.phone}")
                }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("কপি")
                }
            }
            InfoLine(Icons.Default.LocationOn, donor.area.ifBlank { "এলাকা দেওয়া নেই" })
            InfoLine(Icons.Default.DateRange, "সর্বশেষ রক্তদান: ${donor.lastDonation.ifBlank { "তথ্য নেই" }}")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${donor.phone}")))
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Call, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("কল করুন")
                }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "সম্পাদনা", tint = Navy) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "মুছুন", tint = BloodRed) }
            }
        }
    }
}

@Composable
private fun InfoLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = BloodRed, modifier = Modifier.size(18.dp))
        Text(text, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun DonorForm(initial: Donor?, onDismiss: () -> Unit, onSave: (Donor) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var group by remember { mutableStateOf(initial?.bloodGroup ?: "A+") }
    var area by remember { mutableStateOf(initial?.area ?: "") }
    var last by remember { mutableStateOf(initial?.lastDonation ?: "") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var expanded by remember { mutableStateOf(false) }
    val groups = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")

    val cleanPhone = normalizePhone(phone)
    val cleanDate = toEnglishDigits(last.trim())
    val phoneOk = Regex("01[3-9][0-9]{8}").matches(cleanPhone)
    val dateOk = cleanDate.isEmpty() || isValidPastDate(cleanDate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "নতুন ডোনার" else "ডোনারের তথ্য সম্পাদনা") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("পূর্ণ নাম *") })
                OutlinedTextField(phone, { phone = it }, label = { Text("মোবাইল নম্বর *") }, isError = phone.isNotBlank() && !phoneOk, supportingText = { if (phone.isNotBlank() && !phoneOk) Text("সঠিক ১১ ডিজিটের নম্বর দিন") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                Box {
                    OutlinedButton(onClick = { expanded = true }) { Text("রক্তের গ্রুপ: $group") }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        groups.forEach { g -> DropdownMenuItem(text = { Text(g) }, onClick = { group = g; expanded = false }) }
                    }
                }
                OutlinedTextField(area, { area = it }, label = { Text("এলাকা / ঠিকানা") })
                OutlinedTextField(last, { last = it }, label = { Text("সর্বশেষ রক্তদানের তারিখ (যেমন 2026-10-15)") }, isError = !dateOk, supportingText = { if (!dateOk) Text("বছর-মাস-দিন আকারে সঠিক তারিখ দিন") })
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(active, { active = it }); Text("সক্রিয় ডোনার")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && phoneOk && dateOk,
                onClick = { onSave(Donor(initial?.id ?: "", name, cleanPhone, group, area, cleanDate, active)) }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}


private fun toEnglishDigits(value: String): String =
    value.map { if (it in '\u09E6'..'\u09EF') '0' + (it - '\u09E6') else it }.joinToString("")

private fun normalizePhone(value: String): String {
    val digits = toEnglishDigits(value).filterNot { it == ' ' || it == '-' }
    return when {
        digits.startsWith("+880") -> "0" + digits.removePrefix("+880")
        digits.startsWith("880") -> "0" + digits.removePrefix("880")
        else -> digits
    }
}

private fun isValidPastDate(value: String): Boolean {
    if (!Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value)) return false
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val date = runCatching { format.parse(value) }.getOrNull() ?: return false
    return !date.after(Date())
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label কপি হয়েছে", Toast.LENGTH_SHORT).show()
}
