package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ConnectionItem
import com.example.data.RemoteRingItem
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.theme.DangerRose
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.SuccessEmerald
import com.example.viewmodel.PeopleSearchState
import java.util.Calendar
import java.util.Date

@Composable
fun PeopleScreen(
    currentProfile: UserProfile?,
    connectionsState: UiState<List<ConnectionItem>>,
    ringsState: UiState<List<RemoteRingItem>>,
    searchState: PeopleSearchState,
    authError: String?,
    seenDismissedCount: Int,
    onBack: () -> Unit,
    onRegister: (username: String, password: String) -> Unit,
    onLogin: (username: String, password: String) -> Unit,
    onSignOut: () -> Unit,
    onClearAuthError: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onExecuteSearch: () -> Unit,
    onSendRequest: (UserProfile) -> Unit,
    onRespondRequest: (connId: String, approve: Boolean) -> Unit,
    onRemoveConnection: (connId: String) -> Unit,
    onOpenRemoteRing: (ConnectionItem) -> Unit,
    onMarkActivitySeen: (Int) -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val glass = LocalGlassPalette.current
    val context = LocalContext.current

    val currentUserId = currentProfile?.uid.orEmpty()
    val connections = (connectionsState as? UiState.Success)?.data ?: emptyList()
    val rings = (ringsState as? UiState.Success)?.data ?: emptyList()

    var showActivityPanel by remember { mutableStateOf(false) }
    var isRegisterMode by remember { mutableStateOf(true) }
    var usernameInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val myDismissedSent = remember(rings, currentUserId) {
        if (currentUserId.isBlank()) emptyList()
        else rings.filter { it.fromUid == currentUserId && it.status == "dismissed" }
            .sortedByDescending { it.dismissedAtMillis ?: it.createdAtMillis }
    }
    val hasUnreadActivity = myDismissedSent.size > seenDismissedCount

    val incomingPending = remember(connections, currentUserId) {
        if (currentUserId.isBlank()) emptyList()
        else connections.filter { it.toUid == currentUserId && it.status == "pending" }
    }
    val outgoingPending = remember(connections, currentUserId) {
        if (currentUserId.isBlank()) emptyList()
        else connections.filter { it.fromUid == currentUserId && it.status == "pending" }
    }
    val approvedContacts = remember(connections) {
        connections.filter { it.status == "approved" }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 140.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCard(
                        cornerRadius = 999.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("people_back_button")
                            .clickable { onBack() }
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = "رجوع إلى الإعدادات",
                                tint = glass.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = "الأشخاص",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary
                    )
                }

                // In-App Activity Log Toggle (shown when signed in)
                if (currentProfile != null) {
                    GlassCard(
                        cornerRadius = 999.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("people_activity_toggle")
                            .clickable {
                                val nextOpen = !showActivityPanel
                                showActivityPanel = nextOpen
                                if (nextOpen) {
                                    onMarkActivitySeen(myDismissedSent.size)
                                }
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsNone,
                                contentDescription = "سجل التنبيهات داخل التطبيق",
                                tint = if (showActivityPanel) glass.accent else glass.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                            if (hasUnreadActivity) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(11.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(glass.accent)
                                )
                            }
                        }
                    }
                }
            }

            if (currentProfile == null) {
                // Direct In-App Account Creation & Login Card (ZERO Google Sign-In)
                GlassCard(
                    cornerRadius = 30.dp,
                    strong = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.saah_minimal_icon_1797942304586),
                            contentDescription = "شعار تطبيق ساعة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                        )

                        Text(
                            text = if (isRegisterMode) "إنشاء حساب داخل التطبيق" else "تسجيل الدخول",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "بدون الحاجة لحساب Google — فقط اسم مستخدم وكلمة مرور بسيطة (حتى لو 4 أرقام فقط).",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textMuted,
                            textAlign = TextAlign.Center
                        )

                        // Mode Switcher: إنشاء حساب / تسجيل الدخول
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(glass.glassBgSubtle)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(true to "إنشاء حساب", false to "تسجيل الدخول").forEach { (registerTab, label) ->
                                val selected = isRegisterMode == registerTab
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (selected) glass.glassBgStrong else Color.Transparent)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    1.dp,
                                                    glass.glassSpecular,
                                                    RoundedCornerShape(16.dp)
                                                )
                                            } else Modifier
                                        )
                                        .testTag(if (registerTab) "auth_tab_register" else "auth_tab_login")
                                        .clickable {
                                            isRegisterMode = registerTab
                                            onClearAuthError()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = if (selected) glass.textPrimary else glass.textMuted
                                    )
                                }
                            }
                        }

                        // Username Input
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = usernameInput,
                                onValueChange = {
                                    usernameInput = it
                                    onClearAuthError()
                                },
                                placeholder = { Text("username", color = glass.textMuted) },
                                prefix = { Text("@", color = glass.accent) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                shape = RoundedCornerShape(18.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = glass.accent,
                                    unfocusedBorderColor = glass.glassBorder,
                                    focusedContainerColor = glass.glassBgSubtle,
                                    unfocusedContainerColor = glass.glassBgSubtle,
                                    focusedTextColor = glass.textPrimary,
                                    unfocusedTextColor = glass.textPrimary,
                                    cursorColor = glass.accent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_username_input")
                            )
                        }

                        // Password / 4-Digit PIN Input
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { next ->
                                    if (next.length <= 32) {
                                        passwordInput = next
                                        onClearAuthError()
                                    }
                                },
                                placeholder = {
                                    Text(
                                        "كلمة المرور (4 أرقام أو أكثر)",
                                        color = glass.textMuted,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = glass.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (showPassword) "إخفاء كلمة المرور" else "إظهار كلمة المرور",
                                            tint = glass.textMuted,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (isRegisterMode) {
                                            onRegister(usernameInput, passwordInput)
                                        } else {
                                            onLogin(usernameInput, passwordInput)
                                        }
                                    }
                                ),
                                shape = RoundedCornerShape(18.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = glass.accent,
                                    unfocusedBorderColor = glass.glassBorder,
                                    focusedContainerColor = glass.glassBgSubtle,
                                    unfocusedContainerColor = glass.glassBgSubtle,
                                    focusedTextColor = glass.textPrimary,
                                    unfocusedTextColor = glass.textPrimary,
                                    cursorColor = glass.accent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_pin_input")
                            )
                        }

                        if (!authError.isNullOrBlank()) {
                            Text(
                                text = authError,
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRose,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                if (isRegisterMode) {
                                    onRegister(usernameInput, passwordInput)
                                } else {
                                    onLogin(usernameInput, passwordInput)
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("account_submit_button")
                        ) {
                            Text(
                                text = if (isRegisterMode) "إنشاء الحساب" else "تسجيل الدخول",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            } else {
                // Expandable In-App Activity Log Panel
                AnimatedVisibility(visible = showActivityPanel) {
                    GlassCard(cornerRadius = 26.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "سجل التنبيهات داخل التطبيق",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = glass.textSecondary
                                )
                                TextButton(onClick = { showActivityPanel = false }) {
                                    Text("إغلاق", style = MaterialTheme.typography.labelSmall, color = glass.textMuted)
                                }
                            }

                            if (myDismissedSent.isEmpty()) {
                                Text(
                                    text = "لا يوجد نشاط مسجل بعد",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                )
                            } else {
                                myDismissedSent.take(10).forEach { log ->
                                    GlassCard(cornerRadius = 18.dp, subtle = true) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "تم إيقاف المنبّه بواسطة @${log.toUsername}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = formatArabicShortTime(log.dismissedAtMillis ?: log.createdAtMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SuccessEmerald
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // My Active Account Pill
                GlassCard(cornerRadius = 26.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "حسابك الحالي",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textMuted
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "@${currentProfile.username}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = glass.accent
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(glass.glassBgSubtle)
                                    .border(1.dp, glass.glassBorder, CircleShape)
                                    .testTag("copy_username_button")
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("username", "@${currentProfile.username}"))
                                        onShowToast("تم نسخ اسم المستخدم")
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("نسخ", style = MaterialTheme.typography.labelSmall, color = glass.textPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(glass.glassBgSubtle)
                                    .border(1.dp, glass.glassBorder, CircleShape)
                                    .testTag("switch_account_button")
                                    .clickable {
                                        usernameInput = ""
                                        passwordInput = ""
                                        onSignOut()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("خروج", style = MaterialTheme.typography.labelSmall, color = glass.textMuted)
                            }
                        }
                    }
                }

                // Search Bar (Exact username lookup)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchState.query,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                "ابحث باسم المستخدم لإضافته...",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textMuted
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = glass.textMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onExecuteSearch() }),
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = glass.accent,
                            unfocusedBorderColor = glass.glassBorder,
                            focusedContainerColor = glass.glassBg,
                            unfocusedContainerColor = glass.glassBg,
                            focusedTextColor = glass.textPrimary,
                            unfocusedTextColor = glass.textPrimary,
                            cursorColor = glass.accent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_user_input")
                    )

                    Button(
                        onClick = onExecuteSearch,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("search_user_submit")
                    ) {
                        Text("بحث", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Search Result / Feedback
                if (searchState.error != null) {
                    GlassCard(cornerRadius = 18.dp, subtle = true) {
                        Text(
                            text = searchState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRose,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                } else if (searchState.notFound) {
                    GlassCard(cornerRadius = 18.dp, subtle = true) {
                        Text(
                            text = "لا يوجد حساب مسجّل بهذا الاسم بعد",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                } else if (searchState.result != null) {
                    val found = searchState.result
                    val existingConn = connections.firstOrNull {
                        it.otherUid(currentUserId) == found.uid
                    }
                    GlassCard(cornerRadius = 22.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "@${found.username}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = glass.textPrimary
                                )
                            }
                            when (existingConn?.status) {
                                "approved" -> Text("مضاف", style = MaterialTheme.typography.labelMedium, color = SuccessEmerald)
                                "pending" -> Text("قيد الانتظار", style = MaterialTheme.typography.labelMedium, color = glass.textMuted)
                                else -> Button(
                                    onClick = { onSendRequest(found) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = glass.accent,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("send_request_button")
                                ) {
                                    Text("إضافة", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Incoming Connection Requests
                if (incomingPending.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "طلبات الإضافة الواردة",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textMuted,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        incomingPending.forEach { req ->
                            GlassCard(cornerRadius = 22.dp) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = "@${req.fromUsername}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = glass.textPrimary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onRespondRequest(req.id, true) },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = glass.accent,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("approve_req_${req.id}")
                                        ) {
                                            Text("موافقة", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Button(
                                            onClick = { onRespondRequest(req.id, false) },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = glass.glassBgSubtle,
                                                contentColor = glass.textMuted
                                            ),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("decline_req_${req.id}")
                                        ) {
                                            Text("رفض", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Outgoing Pending Requests
                if (outgoingPending.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "طلبات مرسلة قيد الموافقة",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textMuted,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        outgoingPending.forEach { req ->
                            GlassCard(cornerRadius = 22.dp, subtle = true) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = "@${req.toUsername}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = glass.textSecondary
                                        )
                                    }
                                    Text(
                                        text = "بانتظار الموافقة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.textMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // Approved Contacts List
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "الأشخاص المضافون",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textMuted
                        )
                        Text(
                            text = "اضغط للتنبيه",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textMuted
                        )
                    }

                    if (approvedContacts.isEmpty()) {
                        GlassCard(cornerRadius = 26.dp, subtle = true) {
                            Text(
                                text = "لم تضف أي شخص بعد. ابحث باسم المستخدم أعلاه لإرسال طلب إضافة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp)
                            )
                        }
                    } else {
                        approvedContacts.forEach { conn ->
                            val otherHandle = conn.otherUsername(currentUserId)
                            val otherUid = conn.otherUid(currentUserId)
                            val latestRing = rings
                                .filter { it.fromUid == currentUserId && it.toUid == otherUid }
                                .maxByOrNull { it.createdAtMillis }

                            val statusText = when {
                                latestRing == null -> "جاهز للتنبيه"
                                latestRing.status == "ringing" -> "جاري الرنين الآن..."
                                else -> "تم الإيقاف • ${formatArabicShortTime(latestRing.dismissedAtMillis ?: latestRing.createdAtMillis)}"
                            }
                            val statusColor = when {
                                latestRing?.status == "ringing" -> glass.accent
                                latestRing?.status == "dismissed" -> SuccessEmerald
                                else -> glass.textMuted
                            }

                            GlassCard(
                                cornerRadius = 26.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("contact_card_$otherHandle")
                                    .clickable { onOpenRemoteRing(conn) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(glass.glassBgSubtle)
                                                .border(1.dp, glass.glassBorder, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = otherHandle.firstOrNull()?.uppercase() ?: "?",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = glass.accent
                                            )
                                        }
                                        Column {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    text = "@$otherHandle",
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = glass.textPrimary
                                                )
                                            }
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColor
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onRemoveConnection(conn.id) },
                                            modifier = Modifier.testTag("remove_contact_${conn.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "إزالة الشخص",
                                                tint = glass.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(glass.accentSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.NotificationsActive,
                                                contentDescription = "فتح شاشة التنبيه",
                                                tint = glass.accent,
                                                modifier = Modifier.size(19.dp)
                                            )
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
}

fun formatArabicShortTime(tsMillis: Long?): String {
    if (tsMillis == null || tsMillis <= 0L) return ""
    val cal = Calendar.getInstance().apply { time = Date(tsMillis) }
    val h24 = cal.get(Calendar.HOUR_OF_DAY)
    val h12 = if (h24 % 12 == 0) 12 else h24 % 12
    val m = cal.get(Calendar.MINUTE)
    val period = if (h24 >= 12) "م" else "ص"
    return "$h12:${"%02d".format(m)} $period"
}
