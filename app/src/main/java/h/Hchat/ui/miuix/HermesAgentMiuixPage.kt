package h.Hchat.ui.miuix

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import h.Hchat.hooks.items.autoreply.AutoReplyHermesAccessToken
import h.Hchat.hooks.items.autoreply.AutoReplyHermesConfig
import h.Hchat.hooks.items.autoreply.AutoReplyHermesModelClient
import h.Hchat.hooks.items.autoreply.AutoReplyHermesSettings
import h.Hchat.hooks.items.autoreply.AutoReplyRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HermesAgentMiuixPage(context: Context, onBack: () -> Unit) {
    val settings = remember(context) { AutoReplyHermesSettings(context) }
    val initial = remember(settings) { runCatching { settings.config() } }
    val config = initial.getOrDefault(AutoReplyHermesConfig())
    var key by remember { mutableStateOf(config.apiKey) }
    var base by remember { mutableStateOf(config.apiBaseUrl) }
    var path by remember { mutableStateOf(config.apiPath) }
    var model by remember { mutableStateOf(config.model) }
    var prompt by remember { mutableStateOf(config.systemPrompt) }
    var stream by remember { mutableStateOf(config.stream) }
    var clearOnSave by remember { mutableStateOf(config.clearContextOnSave) }
    var status by remember { mutableStateOf(initial.exceptionOrNull()?.message.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var activeOperation by remember { mutableStateOf("") }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsPage by remember { mutableStateOf(false) }
    var modelQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val modelsState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun current() = AutoReplyHermesConfig(key, base, path, model, prompt, stream, clearOnSave).normalized()
    fun validateGateway(value: String): String {
        val normalized = AutoReplyHermesModelClient.normalizedGatewayBase(value)
        val url = normalized.toHttpUrlOrNull() ?: error("服务器地址格式错误")
        require(!h.Hchat.hooks.items.autoreply.isDeviceHost(url.host)) { "当前页面仅用于远程服务器，请填写服务器域名或公网 IP" }
        return normalized
    }
    fun saveLocal() {
        if (busy) { Toast.makeText(context, "请等待当前请求完成", Toast.LENGTH_SHORT).show(); return }
        runCatching {
            val draft = current()
            val next = if (draft.apiBaseUrl.isBlank() && draft.apiKey.isBlank() && draft.model.isBlank()) draft else {
                require(draft.model.isNotBlank()) { "请先选择或填写服务器模型" }
                require(draft.apiKey.isNotBlank() && draft.apiKey.all { it.code in 33..126 }) { "服务器访问令牌含空白或无效字符" }
                require(draft.apiPath.trim('/') == "chat/completions") { "Hermes Gateway 的 API 路径应为 /chat/completions" }
                draft.copy(apiBaseUrl = validateGateway(draft.apiBaseUrl))
            }
            val previous = settings.config()
            // 连接身份变化必须轮换客户端周期，不能由可选的“保存后清空”开关绕过。
            if (previous.connectionFingerprint() != next.connectionFingerprint()) {
                AutoReplyRuntime.clearHermesHistories()
            } else if (clearOnSave) {
                AutoReplyRuntime.clearHermesHistories()
            }
            settings.save(next)
        }.onSuccess { status = "服务器 Hermes 配置已保存" }
            .onFailure { status = it.message ?: "保存失败" }
        Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
    }
    fun editConnection(block: () -> Unit) {
        if (busy) Toast.makeText(context, "请等待当前请求完成后再修改服务器连接", Toast.LENGTH_SHORT).show() else block()
    }
    fun operation(action: String, block: suspend () -> String) {
        if (busy) { Toast.makeText(context, "正在$activeOperation，请等待完成", Toast.LENGTH_SHORT).show(); return }
        busy = true; activeOperation = action; status = "正在$action…"
        scope.launch {
            try { status = block() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { status = e.message ?: "请求失败，请检查服务器配置" }
            finally { busy = false; activeOperation = "" }
            Toast.makeText(context, status, Toast.LENGTH_LONG).show()
        }
    }
    fun feedback(action: String, fallback: String) = if (activeOperation == action) status else fallback

    SettingsRouteTransition(targetState = modelsPage, label = "HermesAgentRoute", depthOf = { if (it) 1 else 0 }) { showModels ->
        val scroll = MiuixScrollBehavior()
        PageScaffold(title = if (showModels) "服务器模型选择" else "Hermes Agent", largeTitle = if (showModels) "服务器模型选择" else "Hermes Agent", scrollBehavior = scroll,
            onBack = { if (showModels) modelsPage = false else onBack() },
            bottomBar = { if (showModels) BottomActionBar("返回配置", { modelsPage = false }) else BottomActionBar("保存配置", { saveLocal() }, "返回", onBack) }) { padding ->
            LazyColumn(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection), state = if (showModels) modelsState else listState,
                contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 84.dp)) {
                if (showModels) {
                    item { SmallTitle(text = "服务器模型 · ${models.size}") }
                    item { SettingsCard { InputRow("搜索", "输入模型名称", modelQuery) { modelQuery = it } } }
                    items(models.filter { it.contains(modelQuery.trim(), ignoreCase = true) }, key = { it }) { id ->
                        SettingsCard(Modifier.padding(top = 8.dp)) { ActionRow(id, if (id == model) "已选择" else "点击选择，返回后保存") { model = id; Toast.makeText(context, "已选择 $id", Toast.LENGTH_SHORT).show() } }
                    }
                    if (models.isEmpty()) item { SettingsCard { EmptyText("服务器没有返回模型，请检查 API 配置。") } }
                } else {
                    item { SmallTitle(text = "服务器连接") }
                    item { SettingsCard {
                        HermesDescriptionRow("接入方式", "请填写Hermes Agent服务器地址、 API Key")
                        InsetDivider()
                        InputRow("Hermes服务器地址", "支持 HTTP / HTTPS，例如 https://hermes.example.invalid/v1", base) { editConnection {
                            if (base != it) { base = it; model = ""; models = emptyList(); modelQuery = "" }
                        } }
                        InsetDivider()
                        HermesSecretRow("Hermes API Key", "服务器 Hermes 的 API_SERVER_KEY，只保存在模块私有配置中", key) { editConnection { key = AutoReplyHermesAccessToken.normalize(it); models = emptyList() } }
                        InsetDivider()
                        ActionRow("验证并获取模型", feedback("验证并获取模型", "调用服务器 /v1/models，不会请求模型生成")) {
                            val server = base; val token = key
                            operation("验证并获取模型") {
                                val normalized = withContext(Dispatchers.IO) { validateGateway(server) }
                                require(token.isNotBlank()) { "请填写服务器访问令牌" }
                                val values = withContext(Dispatchers.IO) { AutoReplyHermesModelClient.gatewayModels(normalized, token) }
                                base = normalized; models = values; modelQuery = ""; require(values.isNotEmpty()) { "服务器返回的模型列表为空" }; modelsPage = true
                                "服务器连接成功，已获取 ${values.size} 个模型"
                            }
                        }
                        InsetDivider()
                        ActionRow("当前模型", model.ifBlank { "尚未选择，先验证并获取模型" }) { if (busy) Toast.makeText(context, "请等待当前请求完成", Toast.LENGTH_SHORT).show() else if (models.isEmpty()) Toast.makeText(context, "请先验证服务器并获取模型", Toast.LENGTH_SHORT).show() else modelsPage = true }
                    } }
                    item { SmallTitle(modifier = Modifier.padding(top = 10.dp), text = "回复设置") }
                    item { SettingsCard {
                        InputRow("模型 ID（可手填）", "服务器 /v1/models 返回的模型别名；服务器换地址后建议重新获取", model) { editConnection { if (model != it) { model = it.trim() } } }
                        InsetDivider()
                        InputRow("API 路径", "默认 /chat/completions；标准 Hermes Gateway 保持默认", path) { editConnection { path = it } }
                        InsetDivider()
                        InputRow("系统指令", "角色设定与回复要求", prompt, minLines = 4) { prompt = it }
                        InsetDivider()
                        SwitchRow(stream, "流式请求", "失败时不自动重发，避免重复执行工具") { stream = it }
                        InsetDivider()
                        SwitchRow(clearOnSave, "保存后清空上下文", "普通保存时可选；连接身份变化时始终开始新会话") { clearOnSave = it }
                    } }
                    item { SmallTitle(modifier = Modifier.padding(top = 10.dp), text = "会话与状态") }
                    item { SettingsCard {
                        ActionRow("测试连通性", "实际请求当前模型，可能产生模型费用") { val draft = current(); operation("测试连通性") { val value = draft.copy(apiBaseUrl = validateGateway(draft.apiBaseUrl)).toAiConfig(); withContext(Dispatchers.IO) { AutoReplyRuntime.testAiConnectivity(value) } } }
                        InsetDivider()
                        ActionRow("立即清空 Hermes 上下文", "开始新对话；服务器长期记忆和历史文件保留") { AutoReplyRuntime.clearHermesHistories(); status = "Hermes 上下文已清空" }
                        InsetDivider()
                        HermesDescriptionRow("状态", status.ifBlank {
                            "填写服务器地址和 API Key。\n验证并选择模型后，点击“保存配置”。\n服务器地址可随时更换。"
                        })
                        InsetDivider()
                        HermesDescriptionRow("记忆范围", "服务器保存聊天历史、技能和长期记忆。\n清空上下文只开启新会话，不删除数据。")
                        InsetDivider()
                        ActionRow("官方文档", "打开 Hermes Agent 官方文档") { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/NousResearch/hermes-agent/blob/main/website/docs/getting-started/installation.md")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show() } }
                    } }
                }
            }
        }
    }
}

@Composable
private fun HermesDescriptionRow(title: String, summary: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
        Text(
            summary,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun HermesSecretRow(title: String, summary: String, value: String, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, color = MiuixTheme.colorScheme.onSurface)
        Text(summary, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(MiuixTheme.colorScheme.secondaryVariant), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(value = value, onValueChange = onChange, singleLine = true, visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(), textStyle = TextStyle(color = MiuixTheme.colorScheme.onSurface, fontSize = 14.sp),
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp))
            Box(Modifier.size(48.dp).semantics { stateDescription = if (visible) "已显示" else "已隐藏" }.clickable(role = Role.Button) { visible = !visible }, contentAlignment = Alignment.Center) {
                Image(imageVector = if (visible) NavIcons.HideSecret else NavIcons.ShowSecret, contentDescription = if (visible) "隐藏$title" else "显示$title", colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary), modifier = Modifier.size(22.dp))
            }
        }
    }
}
