package com.example.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.drive.DriveBridgePreferencesStore
import com.example.data.drive.GoogleDriveImageService
import com.example.data.model.BusinessPartner
import com.example.data.model.PartnerType
import com.example.data.model.ProductItem
import com.example.data.model.WeightUnit
import com.example.ui.theme.LedgerNumberStyle
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProductsCatalogTab(
    products: List<ProductItem>,
    partners: List<BusinessPartner>,
    canWriteProducts: Boolean,
    canDeleteProducts: Boolean,
    canExportReports: Boolean,
    onSaveProduct: (ProductItem) -> Unit,
    onDeleteProduct: (ProductItem) -> Unit,
    onExportProducts: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCustomerFilter by remember { mutableStateOf<String?>(null) }
    var editingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf<ProductItem?>(null) }
    var previewingImageProduct by remember { mutableStateOf<ProductItem?>(null) }
    var showAutoUploadGuide by remember { mutableStateOf(false) }
    val bridgeConfig by remember(context) {
        DriveBridgePreferencesStore.observeResolvedConfig(context)
    }.collectAsStateWithLifecycle(initialValue = DriveBridgePreferencesStore.defaultBuildConfig())
    val isAutoUploadConfigured = bridgeConfig.isBridgeConfigured

    val customerNames = remember(products) {
        products.mapNotNull { it.customerName.trim().takeIf { name -> name.isNotBlank() } }
            .distinct()
            .sorted()
    }

    val totalWeightKg = remember(products) { products.sumOf { it.weightInKg() } }

    val filteredProducts = remember(products, searchQuery, selectedCustomerFilter) {
        val q = searchQuery.trim().lowercase()
        products.filter { item ->
            val matchesCustomer = selectedCustomerFilter == null ||
                item.customerName.equals(selectedCustomerFilter, ignoreCase = true)
            val matchesSearch = q.isBlank() ||
                item.name.lowercase().contains(q) ||
                item.productCode.lowercase().contains(q) ||
                item.customerName.lowercase().contains(q) ||
                item.notes.lowercase().contains(q)
            matchesCustomer && matchesSearch
        }
    }

    fun openDriveLinkSafely(rawUrl: String) {
        val normalized = GoogleDriveImageService.validateAndNormalizeDriveUrl(rawUrl).getOrNull() ?: return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized.viewUrl))
            context.startActivity(intent)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero KPI Banner for Product Catalog
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("products_hero_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF0D3B2E),
                                    Color(0xFF155644),
                                    Color(0xFF0A2E24)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "DANH MỤC SẢN PHẨM & GIA CÔNG",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFC5E6D8),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Tên sản phẩm, trọng lượng, khách hàng • Ảnh lưu trên Google Drive",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            if (canExportReports && products.isNotEmpty()) {
                                Surface(
                                    onClick = onExportProducts,
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier.testTag("products_export_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Download,
                                            contentDescription = "Xuất danh mục sản phẩm",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Xuất file",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ProductHeroMetric(
                                label = "Tổng sản phẩm",
                                value = "${products.size} SP",
                                valueColor = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            ProductHeroMetric(
                                label = "Tổng trọng lượng",
                                value = formatWeightDisplay(totalWeightKg, WeightUnit.KG),
                                valueColor = Color(0xFFE7BD67),
                                modifier = Modifier.weight(1.2f)
                            )
                            ProductHeroMetric(
                                label = "Khách hàng",
                                value = "${customerNames.size} KH",
                                valueColor = Color(0xFF86EFAC),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Default Google Drive Product Folder & Auto-Upload status strip
                        Surface(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        GoogleDriveImageService.buildOpenDriveFolderIntent(context)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("products_default_drive_folder_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isAutoUploadConfigured) Icons.Filled.CloudDone else Icons.Filled.FolderOpen,
                                        contentDescription = "Thư mục Google Drive mặc định",
                                        tint = if (isAutoUploadConfigured) Color(0xFF86EFAC) else Color(0xFFE7BD67),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = if (isAutoUploadConfigured) {
                                                "Tự động upload Drive: Đã bật"
                                            } else {
                                                "Thư mục Drive mặc định (ảnh SP)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "drive.google.com/.../1LCxcD...EM71N",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFC5E6D8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { showAutoUploadGuide = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isAutoUploadConfigured) {
                                        Color(0xFF86EFAC).copy(alpha = 0.18f)
                                    } else {
                                        Color(0xFFE7BD67).copy(alpha = 0.22f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isAutoUploadConfigured) Color(0xFF86EFAC) else Color(0xFFE7BD67)
                                    ),
                                    modifier = Modifier.testTag("products_drive_guide_btn")
                                ) {
                                    Text(
                                        text = if (isAutoUploadConfigured) "Cấu hình" else "Bật tự động",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAutoUploadConfigured) Color(0xFF86EFAC) else Color(0xFFE7BD67),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (canWriteProducts) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                            Button(
                                onClick = {
                                    editingProduct = null
                                    showFormDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_product_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Thêm sản phẩm mới")
                            }
                        }
                    }
                }
            }
        }

        // Search + Customer Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm tên sản phẩm, mã SP, khách hàng...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Tìm sản phẩm") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("products_search_input")
                )

                if (customerNames.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCustomerFilter == null,
                            onClick = { selectedCustomerFilter = null },
                            label = { Text("Tất cả KH (${products.size})") }
                        )
                        customerNames.forEach { customer ->
                            FilterChip(
                                selected = selectedCustomerFilter == customer,
                                onClick = {
                                    selectedCustomerFilter = if (selectedCustomerFilter == customer) null else customer
                                },
                                label = {
                                    Text(
                                        text = customer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        if (filteredProducts.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (products.isEmpty()) "Chưa có sản phẩm nào" else "Không tìm thấy sản phẩm phù hợp",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Nhấn \"Thêm sản phẩm mới\" để lưu tên sản phẩm, trọng lượng, ảnh trên Google Drive và khách hàng đặt gia công.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredProducts, key = { it.id.ifBlank { it.productCode } }) { product ->
                ProductItemCard(
                    product = product,
                    canWrite = canWriteProducts,
                    canDelete = canDeleteProducts,
                    onPreviewImage = {
                        if (product.hasImage()) {
                            previewingImageProduct = product
                        }
                    },
                    onOpenDrive = { openDriveLinkSafely(product.imageDriveUrl) },
                    onEdit = {
                        editingProduct = product
                        showFormDialog = true
                    },
                    onDelete = { confirmingDelete = product }
                )
            }
        }
    }

    if (showFormDialog) {
        val nextCode = remember(products.size) {
            "SP-${(products.size + 1).toString().padStart(3, '0')}"
        }
        ProductFormDialog(
            existing = editingProduct,
            suggestedCode = nextCode,
            partners = partners,
            onDismiss = {
                showFormDialog = false
                editingProduct = null
            },
            onSave = { item ->
                onSaveProduct(item)
                showFormDialog = false
                editingProduct = null
            }
        )
    }

    if (confirmingDelete != null) {
        val target = confirmingDelete!!
        AlertDialog(
            onDismissRequest = { confirmingDelete = null },
            title = { Text("Xóa sản phẩm?") },
            text = {
                Text("Bạn có chắc muốn xóa sản phẩm \"${target.name}\" (${target.productCode}) khỏi danh mục?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProduct(target)
                        confirmingDelete = null
                    }
                ) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = null }) { Text("Hủy") }
            }
        )
    }

    if (previewingImageProduct != null) {
        val prod = previewingImageProduct!!
        ZoomableProductImageDialog(
            title = prod.name,
            subtitle = "${prod.productCode} • ${formatWeightDisplay(prod.weightValue, prod.resolvedWeightUnit())}",
            customerName = prod.customerName,
            notes = prod.notes,
            driveUrl = prod.imageDriveUrl,
            driveFileId = prod.imageDriveFileId,
            legacyBase64 = prod.imageBase64,
            onOpenDrive = { url -> openDriveLinkSafely(url) },
            onDismiss = { previewingImageProduct = null }
        )
    }

    if (showAutoUploadGuide) {
        DriveAutoUploadGuideDialog(
            bridgeConfig = bridgeConfig,
            canEditConfig = canWriteProducts,
            onDismiss = { showAutoUploadGuide = false }
        )
    }
}

@Composable
internal fun ProductImageDisplay(
    driveUrl: String,
    driveFileId: String,
    legacyBase64: String,
    contentDescription: String,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    thumbnailSizePx: Int = 800
) {
    val context = LocalContext.current
    val resolvedFileId = remember(driveUrl, driveFileId) {
        driveFileId.trim().takeIf { it.isNotBlank() }
            ?: GoogleDriveImageService.extractDriveFileId(driveUrl)
    }

    if (!resolvedFileId.isNullOrBlank()) {
        val primaryThumb = remember(resolvedFileId, thumbnailSizePx) {
            GoogleDriveImageService.thumbnailPreviewUrl(resolvedFileId, thumbnailSizePx)
        }
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(primaryThumb)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = "Ảnh lưu trên Google Drive",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            modifier = modifier
        )
    } else {
        val legacyBitmap = remember(legacyBase64) {
            if (legacyBase64.isNotBlank()) decodeBase64ToImageBitmap(legacyBase64) else null
        }
        if (legacyBitmap != null) {
            Image(
                bitmap = legacyBitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        } else {
            Box(
                modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Inventory2,
                    contentDescription = "Chưa có hình ảnh sản phẩm",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun ProductHeroMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFC5E6D8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = LedgerNumberStyle.fontFamily,
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProductItemCard(
    product: ProductItem,
    canWrite: Boolean,
    canDelete: Boolean,
    onPreviewImage: () -> Unit,
    onOpenDrive: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card_${product.productCode}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Product Image Thumbnail (Google Drive via Coil or legacy base64) — tap to zoom full-screen
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = product.hasImage(), onClick = onPreviewImage)
                    .testTag("product_thumbnail_zoom_${product.productCode}")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ProductImageDisplay(
                        driveUrl = product.imageDriveUrl,
                        driveFileId = product.imageDriveFileId,
                        legacyBase64 = product.imageBase64,
                        contentDescription = "Chạm để phóng to ảnh ${product.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (product.hasImage()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .background(
                                    color = Color.Black.copy(alpha = 0.62f),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .padding(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ZoomIn,
                                contentDescription = "Phóng to ảnh sản phẩm",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }

            // Product Details
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = product.productCode,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Scale,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = formatWeightDisplay(product.weightValue, product.resolvedWeightUnit()),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = LedgerNumberStyle.fontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Business,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = product.customerName.ifBlank { "Chưa gắn khách hàng" },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (product.customerName.isNotBlank()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (product.imageDriveUrl.isNotBlank()) {
                    Surface(
                        onClick = onOpenDrive,
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = "Mở ảnh trên Google Drive",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Ảnh Google Drive • Mở xem",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (product.unitPrice > 0L) {
                    Text(
                        text = "Đơn giá: ${Formatters.formatAccountingVnd(product.unitPrice, showCurrency = true)} / ${product.unitLabel.ifBlank { "Cái" }}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = LedgerNumberStyle.fontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (product.notes.isNotBlank()) {
                    Text(
                        text = product.notes,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canWrite || canDelete) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (canWrite) {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Sửa sản phẩm",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (canDelete) {
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Xóa sản phẩm",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductFormDialog(
    existing: ProductItem?,
    suggestedCode: String,
    partners: List<BusinessPartner>,
    onDismiss: () -> Unit,
    onSave: (ProductItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var productCode by remember { mutableStateOf(existing?.productCode ?: suggestedCode) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var weightText by remember {
        mutableStateOf(
            if (existing != null && existing.weightValue > 0.0) {
                if (existing.weightValue % 1.0 == 0.0) existing.weightValue.toLong().toString()
                else existing.weightValue.toString()
            } else {
                ""
            }
        )
    }
    var weightUnit by remember { mutableStateOf(existing?.resolvedWeightUnit() ?: WeightUnit.KG) }
    var driveUrlInput by remember { mutableStateOf(existing?.imageDriveUrl ?: "") }
    var driveFileId by remember { mutableStateOf(existing?.imageDriveFileId ?: "") }
    var legacyImageBase64 by remember { mutableStateOf(existing?.imageBase64 ?: "") }
    var lastPickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSafImageFile by remember { mutableStateOf<File?>(null) }
    var isUploadingToDrive by remember { mutableStateOf(false) }
    var driveStatusMessage by remember { mutableStateOf<String?>(null) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var showAutoUploadGuide by remember { mutableStateOf(false) }
    var showFormImageZoom by remember { mutableStateOf(false) }
    val bridgeConfig by remember(context) {
        DriveBridgePreferencesStore.observeResolvedConfig(context)
    }.collectAsStateWithLifecycle(initialValue = DriveBridgePreferencesStore.defaultBuildConfig())
    val isAutoUploadConfigured = bridgeConfig.isBridgeConfigured

    var selectedCustomerId by remember { mutableStateOf(existing?.customerId ?: "") }
    var customerName by remember { mutableStateOf(existing?.customerName ?: "") }
    var unitLabel by remember { mutableStateOf(existing?.unitLabel?.ifBlank { "Cái" } ?: "Cái") }
    var unitPriceText by remember {
        mutableStateOf(if (existing != null && existing.unitPrice > 0L) existing.unitPrice.toString() else "")
    }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var formError by remember { mutableStateOf<String?>(null) }

    val customerChoices = remember(partners) {
        val customers = partners.filter {
            val t = it.resolvedType()
            t == PartnerType.CUSTOMER || t == PartnerType.BOTH
        }
        customers.ifEmpty { partners }
    }

    val clipboard = LocalClipboardManager.current

    fun attachLocalPhoto(uri: Uri, statusNote: String, warningMessage: String? = null) {
        scope.launch {
            isUploadingToDrive = true
            imageError = null
            driveStatusMessage = "Đang tối ưu hình ảnh sản phẩm..."
            val compressed = GoogleDriveImageService.compressImageUriToBase64(context, uri)
            isUploadingToDrive = false
            compressed.onSuccess { base64 ->
                legacyImageBase64 = base64
                driveUrlInput = ""
                driveFileId = ""
                driveStatusMessage = statusNote
                imageError = warningMessage
            }.onFailure { err ->
                driveStatusMessage = null
                imageError = err.localizedMessage ?: "Không thể xử lý ảnh đã chọn."
            }
        }
    }

    // SAF fallback launcher: lets user save JPEG directly into Google Drive / device storage
    val saveImageToDriveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { destUri: Uri? ->
        val srcFile = pendingSafImageFile
        pendingSafImageFile = null
        if (destUri != null && srcFile != null && srcFile.exists()) {
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            srcFile.inputStream().use { input -> input.copyTo(out) }
                            out.flush()
                        } ?: error("Không thể ghi tệp ảnh.")
                    }
                }
                writeResult.onSuccess {
                    driveStatusMessage = "Đã lưu ảnh lên Google Drive / bộ nhớ và đính kèm sẵn vào sản phẩm."
                    imageError = null
                }.onFailure {
                    driveStatusMessage = "Ảnh đã được đính kèm trực tiếp vào sản phẩm (bạn có thể bấm Lưu ngay)."
                }
            }
        }
    }

    fun uploadPhotoViaNativeDriveApp(uri: Uri) {
        scope.launch {
            isUploadingToDrive = true
            imageError = null
            driveStatusMessage = "Đang chuẩn bị ảnh lưu lên Google Drive..."
            val prepared = GoogleDriveImageService.prepareProductJpegForDriveUpload(
                context = context,
                imageUri = uri,
                productCode = productCode.ifBlank { suggestedCode }
            )
            isUploadingToDrive = false
            prepared.onSuccess { photo ->
                if (photo.previewBase64.isNotBlank()) {
                    legacyImageBase64 = photo.previewBase64
                    driveUrlInput = ""
                    driveFileId = ""
                }
                val title = name.trim().ifBlank { productCode.ifBlank { suggestedCode } }
                val launchedNative = runCatching {
                    val intent = GoogleDriveImageService.buildSaveToDriveIntent(
                        context = context,
                        imageFile = photo.file,
                        displayTitle = title,
                        targetFolderId = GoogleDriveImageService.DEFAULT_PRODUCTS_FOLDER_ID
                    )
                    context.startActivity(intent)
                }.isSuccess

                if (launchedNative) {
                    driveStatusMessage = "Đã đính kèm ảnh & mở Google Drive để lưu vào thư mục mặc định. Bạn có thể bấm Mở thư mục để xem tệp hoặc dán link ảnh bên dưới."
                    imageError = null
                } else {
                    pendingSafImageFile = photo.file
                    saveImageToDriveDocumentLauncher.launch(photo.fileName)
                }
            }.onFailure { err ->
                driveStatusMessage = null
                imageError = err.localizedMessage ?: "Không thể chuẩn bị ảnh để lưu lên Google Drive."
            }
        }
    }

    fun autoUploadPickedPhoto(uri: Uri) {
        if (!isAutoUploadConfigured) {
            uploadPhotoViaNativeDriveApp(uri)
            return
        }
        scope.launch {
            isUploadingToDrive = true
            imageError = null
            driveStatusMessage = "Đang tự động tải ảnh lên thư mục Drive mặc định..."
            val uploadResult = GoogleDriveImageService.uploadProductImageAutomaticallyToDefaultFolder(
                context = context,
                imageUri = uri,
                productCode = productCode.ifBlank { suggestedCode }
            )
            uploadResult.onSuccess { linkInfo ->
                driveUrlInput = linkInfo.viewUrl
                driveFileId = linkInfo.fileId
                legacyImageBase64 = ""
                driveStatusMessage = "Đã tự động tải ảnh lên thư mục Google Drive mặc định!"
                imageError = null
                isUploadingToDrive = false
            }.onFailure { err ->
                // Preserve compressed image immediately so the user never loses their selected photo
                val fallback = GoogleDriveImageService.compressImageUriToBase64(context, uri)
                isUploadingToDrive = false
                fallback.onSuccess { base64 ->
                    legacyImageBase64 = base64
                    driveUrlInput = ""
                    driveFileId = ""
                    driveStatusMessage = "Đã đính kèm ảnh trực tiếp vào sản phẩm (tự động upload Drive tạm lỗi)."
                    imageError = err.localizedMessage ?: "Không thể tự động tải ảnh lên Google Drive."
                }.onFailure {
                    driveStatusMessage = null
                    imageError = err.localizedMessage ?: "Không thể tự động tải ảnh lên Google Drive."
                }
            }
        }
    }

    // Zero-permission Android Photo Picker: Automatically uploads to default Drive folder when configured,
    // or prepares native Save-to-Drive + instant compressed attachment when not yet configured.
    val drivePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            lastPickedPhotoUri = uri
            autoUploadPickedPhoto(uri)
        }
    }

    fun openGoogleDriveApp() {
        runCatching {
            val intent = GoogleDriveImageService.buildOpenDriveFolderIntent(
                context = context,
                folderUrl = GoogleDriveImageService.DEFAULT_PRODUCTS_FOLDER_URL
            )
            context.startActivity(intent)
        }.onFailure {
            imageError = "Không thể mở thư mục Google Drive mặc định trên thiết bị này."
        }
    }

    val liveParsedFileId = remember(driveUrlInput, driveFileId) {
        GoogleDriveImageService.extractDriveFileId(driveUrlInput)
            ?: driveFileId.takeIf { driveUrlInput.isNotBlank() && it.isNotBlank() }
            ?: ""
    }

    AlertDialog(
        onDismissRequest = { if (!isUploadingToDrive) onDismiss() },
        title = {
            Text(
                text = if (existing == null) "Thêm sản phẩm mới" else "Cập nhật sản phẩm",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Google Drive Image Upload & Preview Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val hasFormImage = driveUrlInput.isNotBlank() || liveParsedFileId.isNotBlank() || legacyImageBase64.isNotBlank()
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isUploadingToDrive && hasFormImage) {
                                        showFormImageZoom = true
                                    }
                                    .testTag("product_form_preview_zoom_btn")
                            ) {
                                if (isUploadingToDrive) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        ProductImageDisplay(
                                            driveUrl = driveUrlInput,
                                            driveFileId = liveParsedFileId,
                                            legacyBase64 = legacyImageBase64,
                                            contentDescription = "Chạm để phóng to ảnh xem trước sản phẩm",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (hasFormImage) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(3.dp)
                                                    .background(
                                                        color = Color.Black.copy(alpha = 0.62f),
                                                        shape = RoundedCornerShape(5.dp)
                                                    )
                                                    .padding(2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ZoomIn,
                                                    contentDescription = "Phóng to ảnh",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Hình ảnh sản phẩm",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        enabled = !isUploadingToDrive,
                                        onClick = {
                                            drivePhotoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("product_pick_photo_btn")
                                    ) {
                                        Icon(
                                            imageVector = if (isAutoUploadConfigured) Icons.Filled.CloudUpload else Icons.Filled.AddPhotoAlternate,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = when {
                                                isAutoUploadConfigured -> "Chọn & Auto Upload"
                                                driveUrlInput.isBlank() && legacyImageBase64.isBlank() -> "Chọn & Tải Drive"
                                                else -> "Đổi ảnh"
                                            },
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    if (driveUrlInput.isNotBlank() || legacyImageBase64.isNotBlank()) {
                                        TextButton(
                                            enabled = !isUploadingToDrive,
                                            onClick = {
                                                driveUrlInput = ""
                                                driveFileId = ""
                                                legacyImageBase64 = ""
                                                driveStatusMessage = null
                                                imageError = null
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "Xóa",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                enabled = !isUploadingToDrive,
                                onClick = ::openGoogleDriveApp,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("product_open_drive_app_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Mở thư mục",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                enabled = !isUploadingToDrive,
                                onClick = { showAutoUploadGuide = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_auto_upload_guide_btn")
                            ) {
                                Icon(
                                    imageVector = if (isAutoUploadConfigured) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isAutoUploadConfigured) "Auto Upload ✓" else "Bật tự động",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }

                        // Configured default Google Drive target folder & auto-upload status strip
                        Surface(
                            onClick = { if (isAutoUploadConfigured) openGoogleDriveApp() else showAutoUploadGuide = true },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_default_drive_folder_chip")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isAutoUploadConfigured) Icons.Filled.CloudDone else Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isAutoUploadConfigured) {
                                        "Tự động upload ngầm → Thư mục Drive mặc định (...EM71N)"
                                    } else {
                                        "Thư mục Drive mặc định (...EM71N) • Chạm 'Bật tự động' để upload ngầm"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = driveUrlInput,
                            onValueChange = { raw ->
                                driveUrlInput = raw
                                driveFileId = GoogleDriveImageService.extractDriveFileId(raw).orEmpty()
                                imageError = null
                                formError = null
                            },
                            label = { Text("Liên kết ảnh Google Drive (tùy chọn)") },
                            placeholder = { Text("https://drive.google.com/file/d/.../view") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = "Liên kết Google Drive",
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    enabled = !isUploadingToDrive,
                                    onClick = {
                                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                        if (pasted.isNotBlank()) {
                                            driveUrlInput = pasted
                                            val parsed = GoogleDriveImageService.extractDriveFileId(pasted)
                                            driveFileId = parsed.orEmpty()
                                            if (parsed != null) {
                                                driveStatusMessage = "Đã dán liên kết ảnh Google Drive hợp lệ."
                                                imageError = null
                                                formError = null
                                            } else {
                                                imageError = "Đường dẫn vừa dán không phải liên kết Google Drive hợp lệ."
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("product_paste_drive_link_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentPaste,
                                        contentDescription = "Dán liên kết Google Drive",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            supportingText = {
                                Text(
                                    text = if (liveParsedFileId.isNotBlank()) {
                                        "Đã nhận diện liên kết Google Drive hợp lệ."
                                    } else {
                                        "Bấm Chọn ảnh để đính kèm ngay, hoặc tải lên Drive rồi dán đường dẫn chia sẻ vào đây."
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            singleLine = true,
                            enabled = !isUploadingToDrive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_drive_url_input")
                        )

                        if (driveStatusMessage != null) {
                            Text(
                                text = driveStatusMessage!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (imageError != null) {
                            val errText = imageError!!
                            Text(
                                text = errText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            if (errText.contains("DriveApp", ignoreCase = true) ||
                                errText.contains("Apps Script", ignoreCase = true) ||
                                errText.contains("UPLOAD_TOKEN", ignoreCase = true) ||
                                errText.contains("Drive API", ignoreCase = true)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = { showAutoUploadGuide = true },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                        modifier = Modifier.testTag("product_fix_drive_error_btn")
                                    ) {
                                        Text(
                                            text = "Mở hướng dẫn & sửa lỗi quyền DriveApp →",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    val retryUri = lastPickedPhotoUri
                                    if (retryUri != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                enabled = !isUploadingToDrive,
                                                onClick = { autoUploadPickedPhoto(retryUri) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("product_retry_auto_upload_btn")
                                            ) {
                                                Text(
                                                    text = "Thử upload lại",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            OutlinedButton(
                                                enabled = !isUploadingToDrive,
                                                onClick = { uploadPhotoViaNativeDriveApp(retryUri) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("product_fallback_native_drive_btn")
                                            ) {
                                                Text(
                                                    text = "Lưu qua app Drive",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = productCode,
                    onValueChange = {
                        productCode = it.uppercase()
                        formError = null
                    },
                    label = { Text("Mã sản phẩm *") },
                    placeholder = { Text("VD: SP-001") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_code_input")
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        formError = null
                    },
                    label = { Text("Tên sản phẩm *") },
                    placeholder = { Text("VD: Khung thép CNC, Trục cơ khí...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )

                // Weight Input + Weight Unit Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { raw ->
                            val filtered = raw.replace(',', '.').filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                weightText = filtered
                                formError = null
                            }
                        },
                        label = { Text("Trọng lượng") },
                        placeholder = { Text("0.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_weight_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        WeightUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = weightUnit == unit,
                                onClick = { weightUnit = unit },
                                label = { Text(unit.labelVi, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                // Customer Selector from BusinessPartner directory + editable text
                if (customerChoices.isNotEmpty()) {
                    Text(
                        text = "Chọn nhanh khách hàng",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        customerChoices.forEach { partner ->
                            val isSelected = selectedCustomerId == partner.id ||
                                customerName.equals(partner.name, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedCustomerId = partner.id
                                    customerName = partner.name
                                },
                                label = {
                                    Text(
                                        text = partner.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        if (customerChoices.none { p -> p.name.equals(it, ignoreCase = true) }) {
                            selectedCustomerId = ""
                        }
                    },
                    label = { Text("Khách hàng") },
                    placeholder = { Text("Nhập hoặc chọn tên khách hàng") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_customer_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = unitLabel,
                        onValueChange = { unitLabel = it },
                        label = { Text("Đơn vị tính") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = unitPriceText,
                        onValueChange = { unitPriceText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Đơn giá (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Quy cách / Ghi chú kỹ thuật") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (formError != null) {
                    Text(
                        text = formError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isUploadingToDrive,
                onClick = {
                    val cleanCode = productCode.trim().uppercase()
                    val cleanName = name.trim()
                    val parsedWeight = weightText.toDoubleOrNull() ?: 0.0
                    val driveValidation = GoogleDriveImageService.validateAndNormalizeDriveUrl(driveUrlInput)
                    when {
                        !cleanCode.matches(Regex("^[a-zA-Z0-9_\\-\\.]+$")) -> {
                            formError = "Mã sản phẩm không hợp lệ (VD: SP-001)."
                        }
                        cleanName.isBlank() -> {
                            formError = "Vui lòng nhập tên sản phẩm."
                        }
                        parsedWeight < 0.0 -> {
                            formError = "Trọng lượng không được âm."
                        }
                        driveValidation.isFailure -> {
                            formError = driveValidation.exceptionOrNull()?.message
                                ?: "Liên kết Google Drive không hợp lệ."
                        }
                        else -> {
                            val driveInfo = driveValidation.getOrNull()
                            onSave(
                                ProductItem(
                                    id = existing?.id ?: "",
                                    userId = existing?.userId ?: "",
                                    productCode = cleanCode,
                                    name = cleanName,
                                    weightValue = parsedWeight,
                                    weightUnit = weightUnit.name,
                                    imageBase64 = if (driveInfo != null) "" else legacyImageBase64,
                                    imageDriveUrl = driveInfo?.viewUrl ?: "",
                                    imageDriveFileId = driveInfo?.fileId ?: "",
                                    customerId = selectedCustomerId,
                                    customerName = customerName.trim(),
                                    unitLabel = unitLabel.trim().ifBlank { "Cái" },
                                    unitPrice = unitPriceText.toLongOrNull() ?: 0L,
                                    notes = notes.trim()
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("product_save_btn")
            ) {
                Text(if (existing == null) "Lưu sản phẩm" else "Cập nhật")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isUploadingToDrive,
                onClick = onDismiss
            ) { Text("Hủy") }
        }
    )

    if (showAutoUploadGuide) {
        DriveAutoUploadGuideDialog(
            bridgeConfig = bridgeConfig,
            canEditConfig = true,
            onDismiss = { showAutoUploadGuide = false }
        )
    }

    if (showFormImageZoom) {
        val parsedWeight = weightText.toDoubleOrNull() ?: 0.0
        ZoomableProductImageDialog(
            title = name.trim().ifBlank { productCode.ifBlank { suggestedCode } },
            subtitle = buildString {
                append(productCode.ifBlank { suggestedCode })
                if (parsedWeight > 0.0) {
                    append(" • ")
                    append(formatWeightDisplay(parsedWeight, weightUnit))
                }
            },
            customerName = customerName.trim(),
            notes = notes.trim(),
            driveUrl = driveUrlInput,
            driveFileId = liveParsedFileId,
            legacyBase64 = legacyImageBase64,
            onOpenDrive = { url ->
                val validated = GoogleDriveImageService.validateAndNormalizeDriveUrl(url).getOrNull()
                val safeUrl = validated?.viewUrl ?: url
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                }
            },
            onDismiss = { showFormImageZoom = false }
        )
    }
}

fun formatWeightDisplay(value: Double, unit: WeightUnit): String {
    val formatted = if (value % 1.0 == 0.0) {
        String.format(Locale("vi", "VN"), "%,.0f", value)
    } else {
        String.format(Locale("vi", "VN"), "%,.2f", value).trimEnd('0').trimEnd(',')
    }
    return "$formatted ${unit.labelVi}"
}

private fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
    return try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
