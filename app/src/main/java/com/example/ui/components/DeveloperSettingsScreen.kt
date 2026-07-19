package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.MainViewModel
import com.example.ui.AiApiKey
import com.example.ui.theme.*
import com.example.R

@Composable
fun DeveloperSettingsScreen(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    val isAuthenticated by viewModel.isDeveloperAuthenticated.collectAsState()
    
    if (!isAuthenticated) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_settings_banner),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)))
            
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = LoopRed, modifier = Modifier.size(64.dp))
                Spacer(modifier = Modifier.height(16.dp))
                Text("منطقة المطورين المحمية", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text("يرجى إدخال كلمة المرور للوصول إلى الإعدادات المتقدمة", color = SoftGreyText, textAlign = TextAlign.Center)
                
                Spacer(modifier = Modifier.height(32.dp))
                
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("كلمة المرor الماستر") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LoopRed,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                        focusedLabelColor = LoopRed,
                        unfocusedLabelColor = SoftGreyText,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Button(
                    onClick = { viewModel.authenticateDeveloper(password) },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LoopRed)
                ) {
                    Text("فتح الصلاحيات", fontWeight = FontWeight.Bold)
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                TextButton(onClick = onDismiss) {
                    Text("إلغاء والرجوع", color = SoftGreyText)
                }
            }
        }
    } else {
        // Dev Settings Content with Professional Layout
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(ObsidianBlack).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SettingsSuggest, contentDescription = null, tint = LoopRed, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("تحكم المطور المتطور", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color.White.copy(alpha = 0.1f))
            }
            
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MidnightGrey),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("إعدادات الواجهة", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        val showNotifIcon by viewModel.showNotificationIcon.collectAsState()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("أيقونة الجرس في الهيدر", color = SoftGreyText, fontSize = 14.sp)
                            Spacer(modifier = Modifier.weight(1f))
                            Switch(
                                checked = showNotifIcon,
                                onCheckedChange = { viewModel.setShowNotificationIcon(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = LoopRed)
                            )
                        }
                    }
                }
            }
            
            item {
                val apiKeys by viewModel.aiApiKeys.collectAsState()
                var showAddDialog by remember { mutableStateOf(false) }
                var editingKey by remember { mutableStateOf<AiApiKey?>(null) }
                
                var inputName by remember { mutableStateOf("") }
                var inputKey by remember { mutableStateOf("") }
                
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MidnightGrey),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = GoldGlow, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("إدارة مفاتيح ذكاء اصطناعي OpenAI API", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "يمكنك إضافة أكثر من مفتاح API لتوزيع الضغط بين سيرفرات المطور وتجنب انقطاع الخدمة.",
                            color = SoftGreyText,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        
                        // Online Status Indicator
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(Color.Green, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "حالة اتصال الموزّع الذكي: متصل ومستقر (توزيع عبء العمل نشط)",
                                color = Color.Green,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // List of Keys
                        if (apiKeys.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("لا توجد مفاتيح مخصصة مضافة حالياً. جاري استخدام المفتاح الماستر الافتراضي للتطبيق.", color = SoftGreyText, fontSize = 11.sp, textAlign = TextAlign.Center)
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                apiKeys.forEach { apiKey ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(apiKey.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (apiKey.key.length > 15) apiKey.key.take(10) + "..." + apiKey.key.takeLast(5) else apiKey.key,
                                                color = SoftGreyText,
                                                fontSize = 10.sp
                                            )
                                        }
                                        
                                        // Edit Button
                                        IconButton(
                                            onClick = {
                                                editingKey = apiKey
                                                inputName = apiKey.name
                                                inputKey = apiKey.key
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = GoldGlow, modifier = Modifier.size(16.dp))
                                        }
                                        
                                        // Delete Button
                                        IconButton(
                                            onClick = { viewModel.deleteAiApiKey(apiKey.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = LoopRed, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // Add Button
                        Button(
                            onClick = {
                                inputName = ""
                                inputKey = ""
                                showAddDialog = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = GoldGlow),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إضافة مفتاح API جديد", color = ObsidianBlack, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
                
                // ADD DIALOG
                if (showAddDialog) {
                    AlertDialog(
                        onDismissRequest = { showAddDialog = false },
                        title = { Text("إضافة مفتاح ذكاء اصطناعي جديد", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = inputName,
                                    onValueChange = { inputName = it },
                                    label = { Text("اسم المفتاح / السيرفر") },
                                    placeholder = { Text("مثال: سيرفر المساعد الرئيسي") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GoldGlow, focusedLabelColor = GoldGlow)
                                )
                                OutlinedTextField(
                                    value = inputKey,
                                    onValueChange = { inputKey = it },
                                    label = { Text("مفتاح API Key") },
                                    placeholder = { Text("token_...") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GoldGlow, focusedLabelColor = GoldGlow)
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    if (inputName.isNotBlank() && inputKey.isNotBlank()) {
                                        viewModel.addAiApiKey(inputKey.trim(), inputName.trim())
                                        showAddDialog = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldGlow)
                            ) {
                                Text("إضافة", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAddDialog = false }) {
                                Text("إلغاء", color = SoftGreyText)
                            }
                        },
                        containerColor = MidnightGrey
                    )
                }
                
                // EDIT DIALOG
                if (editingKey != null) {
                    AlertDialog(
                        onDismissRequest = { editingKey = null },
                        title = { Text("تعديل مفتاح الذكاء الاصطناعي", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = inputName,
                                    onValueChange = { inputName = it },
                                    label = { Text("اسم المفتاح / السيرفر") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GoldGlow, focusedLabelColor = GoldGlow)
                                )
                                OutlinedTextField(
                                    value = inputKey,
                                    onValueChange = { inputKey = it },
                                    label = { Text("مفتاح API Key") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GoldGlow, focusedLabelColor = GoldGlow)
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val id = editingKey?.id
                                    if (id != null && inputName.isNotBlank() && inputKey.isNotBlank()) {
                                        viewModel.updateAiApiKey(id, inputKey.trim(), inputName.trim())
                                        editingKey = null
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldGlow)
                            ) {
                                Text("حفظ التغييرات", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { editingKey = null }) {
                                Text("إلغاء", color = SoftGreyText)
                            }
                        },
                        containerColor = MidnightGrey
                    )
                }
            }
            
            item {
                Button(
                    onClick = { viewModel.logoutDeveloper(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.05f))
                ) {
                    Text("خروج من وضع المطور", color = LoopRed)
                }
            }
        }
    }
}
