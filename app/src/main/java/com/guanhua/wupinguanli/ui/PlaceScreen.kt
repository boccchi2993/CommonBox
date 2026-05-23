package com.guanhua.wupinguanli.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guanhua.wupinguanli.data.Item
import com.guanhua.wupinguanli.viewmodel.PlaceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceScreen(
    placeSlug: String,
    autoAdd: Boolean = false,
    viewModel: PlaceViewModel,
    onBack: () -> Unit
) {
    val place by viewModel.place.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isCreatingPlace by viewModel.isCreatingPlace.collectAsState()
    val isAdding by viewModel.isAdding.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val addSuccess by viewModel.addSuccess.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<Item?>(null) }
    var autoAddConsumed by remember(placeSlug) { mutableStateOf(false) }

    LaunchedEffect(placeSlug) {
        viewModel.loadPlace(placeSlug)
    }

    // 添加成功后关闭弹窗
    LaunchedEffect(addSuccess) {
        if (addSuccess) {
            showAddDialog = false
        }
    }

    // NFC 扫描进入：位置存在则自动弹出添加弹窗（只弹一次）
    LaunchedEffect(autoAdd, place, isLoading) {
        if (autoAdd && !autoAddConsumed && !isLoading && place != null) {
            showAddDialog = true
            autoAddConsumed = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(place?.name ?: placeSlug) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        floatingActionButton = {
            if (place != null) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "添加物品")
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                place == null && !isLoading -> {
                    // 位置不存在，需要首次创建
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                            .align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "新位置",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "标签标识: $placeSlug",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "此标签尚未绑定位置，请先为该位置命名",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        androidx.compose.material3.Button(
                            onClick = { showCreateDialog = true }
                        ) {
                            Text("设置位置名称")
                        }
                    }
                }
                place != null && place!!.items.isEmpty() -> {
                    Text(
                        text = "此位置暂无物品\n点击 + 按钮添加",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                place != null -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(place!!.items, key = { it.id }) { item ->
                            ItemCard(item = item, onClick = { selectedItem = item })
                        }
                    }
                }
            }
        }
    }

    // 创建位置弹窗
    if (showCreateDialog) {
        CreatePlaceDialog(
            placeSlug = placeSlug,
            isCreating = isCreatingPlace,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlace(placeSlug, name)
                showCreateDialog = false
            }
        )
    }

    // 添加物品弹窗（成功后由 LaunchedEffect 关闭）
    if (showAddDialog) {
        AddItemDialog(
            isAdding = isAdding,
            onDismiss = {
                if (!isAdding) showAddDialog = false
            },
            onConfirm = { name, quantity, note ->
                viewModel.addItem(name, quantity, note)
            }
        )
    }

    // 物品详情
    selectedItem?.let { item ->
        ItemDetailDialog(
            item = item,
            onDismiss = { selectedItem = null },
            onDelete = {
                viewModel.softDeleteItem(item.id)
                selectedItem = null
            }
        )
    }

    // 错误
    errorMessage?.let { msg ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text("提示") },
            text = { Text(msg) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { viewModel.clearError() }) {
                    Text("确定")
                }
            }
        )
    }
}

@Composable
fun CreatePlaceDialog(
    placeSlug: String,
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }

    androidx.compose.ui.window.Dialog(onDismissRequest = { if (!isCreating) onDismiss() }) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("设置位置名称", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "标识: $placeSlug",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("位置名称") },
                    placeholder = { Text("例如: 冰箱冷藏中层") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isCreating
                )
                Spacer(modifier = Modifier.height(16.dp))
                androidx.compose.material3.Button(
                    onClick = { onConfirm(name) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = name.isNotBlank() && !isCreating
                ) { Text("确定") }
            }
        }
    }
}
