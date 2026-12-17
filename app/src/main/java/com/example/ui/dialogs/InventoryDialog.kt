package com.example.ui.dialogs

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.Client
import com.example.data.model.Product
import com.example.ui.components.AdvanceDepositPill
import com.example.ui.components.PromoAndAdvanceSection
import com.example.ui.components.PromoBadgePill
import com.example.ui.screens.EmptyBox
import com.example.ui.screens.formatMoney
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BusinessLogoUtils
import com.example.util.parseFiniteDoubleOrDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventorySheet(
    products: List<Product>,
    onDismiss: () -> Unit,
    onAddNewProduct: () -> Unit,
    onEditProduct: (Product) -> Unit,
    clients: List<Client> = emptyList(),
    initialTab: String = "for_sale",
    onAddNewProductWithType: ((forSale: Boolean) -> Unit)? = null,
    onSellProducts: ((items: List<AppointmentProductEntry>, clientId: String?, paymentMethod: String) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showQuickSaleDialog by remember { mutableStateOf(false) }

    val forSaleProducts = remember(products) {
        products.filter { it.forSale }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }
    val internalProducts = remember(products) {
        products.filter { !it.forSale }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 36.dp)
                .testTag("inventory_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Produtos e Estoque",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Segmented Tabs: Para Vender vs Uso Interno
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InventoryModeTab(
                    label = "Para Vender (${forSaleProducts.size})",
                    selected = selectedTab == "for_sale",
                    onClick = { selectedTab = "for_sale" },
                    testTag = "inventory_tab_for_sale",
                    modifier = Modifier.weight(1f)
                )
                InventoryModeTab(
                    label = "Uso Interno (${internalProducts.size})",
                    selected = selectedTab == "internal",
                    onClick = { selectedTab = "internal" },
                    testTag = "inventory_tab_internal",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == "for_sale") {
                if (onSellProducts != null) {
                    OutlinedButton(
                        onClick = { showQuickSaleDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("sell_products_quick_button"),
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.5.dp, OrangePrimary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OrangeDeep)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PointOfSale,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Registrar Venda Rápida", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Button(
                    onClick = {
                        if (onAddNewProductWithType != null) {
                            onAddNewProductWithType(true)
                        } else {
                            onAddNewProduct()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("new_product_button"),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text("+ Novo Produto para Venda", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    if (forSaleProducts.isEmpty()) {
                        EmptyBox(
                            "Nenhum produto para venda",
                            "Cadastre produtos de revenda com foto, preço e estoque para vender no app e no site da agenda."
                        )
                    } else {
                        Column {
                            forSaleProducts.forEachIndexed { index, product ->
                                val isOut = product.qty <= 0
                                val isLow = !isOut && product.qty <= product.minQty
                                val badgeLabel = when {
                                    isOut -> "ESGOTADO"
                                    isLow -> "BAIXO"
                                    else -> "OK"
                                }
                                val badgeColor = when {
                                    isOut -> RedDanger
                                    isLow -> OrangeDeep
                                    else -> GreenSuccess
                                }
                                val thumb = remember(product.photoBase64) {
                                    if (product.photoBase64.isBlank()) null
                                    else BusinessLogoUtils.decodeBase64ToImageBitmap(product.photoBase64)
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onEditProduct(product) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("inventory_product_item_${product.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(52.dp)
                                            .height(39.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(OrangeSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (thumb != null) {
                                            Image(
                                                bitmap = thumb,
                                                contentDescription = product.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.ShoppingBag,
                                                contentDescription = null,
                                                tint = OrangeDeep,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = product.name,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (product.hasActivePromo()) {
                                                PromoBadgePill()
                                            }
                                            if (product.showInBooking && product.qty > 0 && product.effectivePrice() > 0.0) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(GreenSoft)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "No site",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = GreenSuccess
                                                    )
                                                }
                                            }
                                        }
                                        val catPrefix = product.category.trim().takeIf { it.isNotEmpty() }?.let { "$it · " }.orEmpty()
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (product.hasActivePromo()) {
                                                Text(
                                                    text = formatMoney(product.price),
                                                    fontSize = 11.sp,
                                                    color = TextSoft,
                                                    textDecoration = TextDecoration.LineThrough
                                                )
                                            }
                                            Text(
                                                text = "$catPrefix${formatMoney(product.effectivePrice())} · ${product.qty} un",
                                                fontSize = 12.sp,
                                                color = if (product.hasActivePromo()) GreenSuccess else OrangeDeep,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val advLabel = product.formatAdvanceLabel()
                                        if (advLabel.isNotBlank()) {
                                            AdvanceDepositPill(label = advLabel)
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))

                                    Text(
                                        text = badgeLabel,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeColor
                                    )

                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = TextSoft,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                if (index < forSaleProducts.size - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(AppBorder)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Button(
                    onClick = {
                        if (onAddNewProductWithType != null) {
                            onAddNewProductWithType(false)
                        } else {
                            onAddNewProduct()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("new_product_button"),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text("+ Novo Insumo / Gasto", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    if (internalProducts.isEmpty()) {
                        EmptyBox(
                            "Estoque interno vazio",
                            "Cadastre os produtos usados no atendimento para controlar gastos e quantidade."
                        )
                    } else {
                        Column {
                            internalProducts.forEachIndexed { index, product ->
                                val isLow = product.qty <= product.minQty
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onEditProduct(product) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("inventory_product_item_${product.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFEDEDF1)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Inventory2,
                                            contentDescription = null,
                                            tint = Color(0xFF888890),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.size(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(product.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary)
                                        Text(
                                            "${product.qty} un (mín. ${product.minQty}) · custo ${formatMoney(product.cost)}",
                                            fontSize = 11.5.sp,
                                            color = TextSoft
                                        )
                                    }

                                    Text(
                                        text = if (isLow) "BAIXO" else "OK",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isLow) RedDanger else GreenSuccess
                                    )

                                    Spacer(modifier = Modifier.size(4.dp))
                                    Icon(imageVector = Icons.Default.ChevronRight, contentDescription = null, tint = TextSoft, modifier = Modifier.size(16.dp))
                                }

                                if (index < internalProducts.size - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(AppBorder)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuickSaleDialog && onSellProducts != null) {
        QuickProductSaleDialog(
            products = products,
            clients = clients,
            onDismiss = { showQuickSaleDialog = false },
            onConfirmSale = { items, clientId, paymentMethod ->
                onSellProducts(items, clientId, paymentMethod)
                showQuickSaleDialog = false
            }
        )
    }
}

@Composable
private fun InventoryModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) OrangePrimary else Color(0xFFF6F6F8))
            .border(1.dp, if (selected) OrangePrimary else AppBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDialog(
    product: Product?,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, qty: Int, minQty: Int, cost: Double) -> Unit,
    onDelete: (String) -> Unit,
    initialForSale: Boolean = product?.forSale ?: false,
    onSaveFull: ((
        id: String?,
        name: String,
        qty: Int,
        minQty: Int,
        cost: Double,
        forSale: Boolean,
        price: Double,
        description: String,
        category: String,
        photoBase64: String,
        showInBooking: Boolean
    ) -> Unit)? = null,
    onSaveWithPromoAndAdvance: ((
        id: String?,
        name: String,
        qty: Int,
        minQty: Int,
        cost: Double,
        forSale: Boolean,
        price: Double,
        description: String,
        category: String,
        photoBase64: String,
        showInBooking: Boolean,
        promoEnabled: Boolean,
        promoPrice: Double,
        advanceEnabled: Boolean,
        advanceType: String,
        advanceValue: Double
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var forSale by remember(product?.id, initialForSale) { mutableStateOf(product?.forSale ?: initialForSale) }
    var name by remember(product?.id) { mutableStateOf(product?.name ?: "") }
    var qtyStr by remember(product?.id) { mutableStateOf((product?.qty ?: 0).toString()) }
    var minQtyStr by remember(product?.id) { mutableStateOf((product?.minQty ?: 1).toString()) }
    var costStr by remember(product?.id) {
        mutableStateOf(
            if (product != null && product.cost > 0.0) String.format(Locale.US, "%.2f", product.cost) else ""
        )
    }
    var priceStr by remember(product?.id) {
        mutableStateOf(
            if (product != null && product.price > 0.0) String.format(Locale.US, "%.2f", product.price) else ""
        )
    }
    var promoEnabled by remember(product?.id) { mutableStateOf(product?.promoEnabled ?: false) }
    var promoPriceStr by remember(product?.id) {
        mutableStateOf(
            if (product != null && product.promoPrice > 0.0) String.format(Locale.US, "%.2f", product.promoPrice) else ""
        )
    }
    var advanceEnabled by remember(product?.id) { mutableStateOf(product?.advanceEnabled ?: false) }
    var advanceType by remember(product?.id) { mutableStateOf(product?.advanceType ?: Product.ADVANCE_TYPE_FIXED) }
    var advanceValueStr by remember(product?.id) {
        mutableStateOf(
            if (product != null && product.advanceValue > 0.0) {
                if (product.advanceType == Product.ADVANCE_TYPE_PERCENT && product.advanceValue % 1.0 == 0.0) {
                    product.advanceValue.toInt().toString()
                } else {
                    String.format(Locale.US, "%.2f", product.advanceValue)
                }
            } else ""
        )
    }
    var category by remember(product?.id) { mutableStateOf(product?.category ?: "") }
    var description by remember(product?.id) { mutableStateOf(product?.description ?: "") }
    var showInBooking by remember(product?.id) { mutableStateOf(product?.showInBooking ?: true) }
    var photoBase64 by remember(product?.id) { mutableStateOf(product?.photoBase64 ?: "") }

    var isProcessingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val photoPreview = remember(photoBase64) {
        if (photoBase64.isBlank()) null else BusinessLogoUtils.decodeBase64ToImageBitmap(photoBase64)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingPhoto = true
                photoError = null
                val res = withContext(Dispatchers.IO) {
                    BusinessLogoUtils.decodeUriToBitmapForEditing(context, uri)
                }
                isProcessingPhoto = false
                res.onSuccess { bmp ->
                    pendingCropBitmap = bmp
                }.onFailure {
                    photoError = it.message ?: "Não foi possível carregar a imagem."
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp)
                .testTag("product_form")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (product != null) "Editar produto" else if (forSale) "Novo produto para venda" else "Novo insumo interno",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar", tint = TextSoft)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Mode selector: Para Vender vs Uso Interno
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InventoryModeTab(
                    label = "Para Vender",
                    selected = forSale,
                    onClick = { forSale = true },
                    testTag = "product_mode_for_sale",
                    modifier = Modifier.weight(1f)
                )
                InventoryModeTab(
                    label = "Uso Interno",
                    selected = !forSale,
                    onClick = { forSale = false },
                    testTag = "product_mode_internal",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val standardTextFieldColors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedLabelColor = OrangePrimary,
                unfocusedLabelColor = TextSoft,
                focusedPlaceholderColor = TextSoft,
                unfocusedPlaceholderColor = TextSoft,
                focusedBorderColor = OrangePrimary,
                unfocusedBorderColor = AppBorder
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do produto *") },
                placeholder = {
                    Text(
                        if (forSale) "Ex: Óleo hidratante, Esmalte em gel, Sérum..."
                        else "Ex: Base em gel, Acetona, Algodão..."
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_name_input"),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            if (forSale) {
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it },
                        label = { Text("Preço de venda (R$) *") },
                        placeholder = { Text("0.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_price_input"),
                        shape = RoundedCornerShape(11.dp),
                        singleLine = true,
                        colors = standardTextFieldColors
                    )

                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it.take(40) },
                        label = { Text("Categoria (opcional)") },
                        placeholder = { Text("Ex: Cuidados, Kits...") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_category_input"),
                        shape = RoundedCornerShape(11.dp),
                        singleLine = true,
                        colors = standardTextFieldColors
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(240) },
                    label = { Text("Descrição para o cliente (opcional)") },
                    placeholder = { Text("Detalhes, volume ou benefícios do produto") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_description_input"),
                    shape = RoundedCornerShape(11.dp),
                    singleLine = false,
                    minLines = 2,
                    maxLines = 3,
                    colors = standardTextFieldColors
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Foto 4:3 na vitrine
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
                        .background(Color(0xFFFAFAFC))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Foto do produto na vitrine (4:3, opcional)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(OrangeSoft.copy(alpha = 0.55f))
                            .border(1.dp, AppBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isProcessingPhoto -> CircularProgressIndicator(
                                color = OrangePrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            photoPreview != null -> {
                                Image(
                                    bitmap = photoPreview,
                                    contentDescription = "Foto do produto",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingBag,
                                    contentDescription = null,
                                    tint = OrangeDeep,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "Adicione uma foto para destacar na vitrine",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OrangeDeep
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!isProcessingPhoto) {
                                    photoError = null
                                    try {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } catch (_: Exception) {
                                        photoError = "Não foi possível abrir a galeria."
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OrangePrimary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_product_photo_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (photoBase64.isNotBlank()) "Trocar foto" else "Escolher foto",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OrangeDeep
                            )
                        }
                        if (photoBase64.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    if (!isProcessingPhoto) {
                                        photoError = null
                                        scope.launch {
                                            val existingBmp = withContext(Dispatchers.IO) {
                                                BusinessLogoUtils.decodeBase64ToBitmap(photoBase64)
                                            }
                                            if (existingBmp != null) {
                                                pendingCropBitmap = existingBmp
                                            } else {
                                                photoError = "Escolha uma nova foto para ajustar o recorte."
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("adjust_product_photo_crop_button")
                            ) {
                                Icon(Icons.Default.Crop, contentDescription = "Ajustar 4:3", tint = OrangeDeep, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ajustar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                            }
                            OutlinedButton(
                                onClick = { photoBase64 = ""; photoError = null },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("remove_product_photo_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remover foto", tint = RedDanger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    photoError?.let {
                        Text(text = it, fontSize = 11.5.sp, color = RedDanger)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                        .background(Color(0xFFFAFAFC))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Mostrar no site de agendamento",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Visível na vitrine quando houver estoque",
                            fontSize = 11.5.sp,
                            color = TextSoft
                        )
                    }
                    Switch(
                        checked = showInBooking,
                        onCheckedChange = { showInBooking = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = OrangePrimary
                        ),
                        modifier = Modifier.testTag("product_show_in_booking_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val parsedRegularProdPrice = priceStr.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                PromoAndAdvanceSection(
                    tagPrefix = "product",
                    regularPrice = parsedRegularProdPrice,
                    promoEnabled = promoEnabled,
                    onPromoEnabledChange = { promoEnabled = it },
                    promoPriceText = promoPriceStr,
                    onPromoPriceTextChange = { promoPriceStr = it },
                    advanceEnabled = advanceEnabled,
                    onAdvanceEnabledChange = { advanceEnabled = it },
                    advanceType = advanceType,
                    onAdvanceTypeChange = { advanceType = it },
                    advanceValueText = advanceValueStr,
                    onAdvanceValueTextChange = { advanceValueStr = it },
                    itemKindLabel = "produto"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = qtyStr,
                    onValueChange = { qtyStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Quantidade") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_qty_input"),
                    shape = RoundedCornerShape(11.dp),
                    singleLine = true,
                    colors = standardTextFieldColors
                )

                OutlinedTextField(
                    value = minQtyStr,
                    onValueChange = { minQtyStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Estoque mínimo") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_min_qty_input"),
                    shape = RoundedCornerShape(11.dp),
                    singleLine = true,
                    colors = standardTextFieldColors
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = costStr,
                onValueChange = { costStr = it },
                label = { Text(if (forSale) "Custo unitário (opcional, R$)" else "Custo unitário (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_cost_input"),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isBlank()) {
                        Toast.makeText(context, "Informe o nome do produto", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val qty = (qtyStr.toIntOrNull() ?: 0).coerceAtLeast(0)
                    val min = (minQtyStr.toIntOrNull() ?: 1).coerceAtLeast(0)
                    val cost = costStr.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    if (onSaveWithPromoAndAdvance != null || onSaveFull != null) {
                        val salePrice = priceStr.parseFiniteDoubleOrDefault(-1.0)
                        if (forSale && (!salePrice.isFinite() || salePrice <= 0.0)) {
                            Toast.makeText(context, "Informe um preço de venda válido", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val resolvedSalePrice = if (forSale) salePrice.coerceAtLeast(0.0) else (salePrice.takeIf { it.isFinite() && it >= 0.0 } ?: (product?.price ?: 0.0))
                        val parsedPromo = promoPriceStr.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                        val parsedAdv = advanceValueStr.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                        if (forSale && promoEnabled && (parsedPromo <= 0.0 || parsedPromo >= resolvedSalePrice)) {
                            Toast.makeText(context, "O preço promocional deve ser menor que o valor normal", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val effPrice = if (forSale && promoEnabled) parsedPromo else resolvedSalePrice
                        if (forSale && advanceEnabled) {
                            val isPct = advanceType.equals(Product.ADVANCE_TYPE_PERCENT, ignoreCase = true)
                            if (isPct && (parsedAdv <= 0.0 || parsedAdv > 100.0)) {
                                Toast.makeText(context, "Informe uma porcentagem de sinal entre 1% e 100%", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (!isPct && (parsedAdv <= 0.0 || (effPrice > 0.0 && parsedAdv > effPrice))) {
                                Toast.makeText(context, "O valor do sinal deve ser maior que zero e até o preço do produto", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                        }
                        if (onSaveWithPromoAndAdvance != null) {
                            onSaveWithPromoAndAdvance(
                                product?.id,
                                trimmedName,
                                qty,
                                min,
                                cost,
                                forSale,
                                resolvedSalePrice,
                                description.trim(),
                                category.trim(),
                                photoBase64,
                                showInBooking,
                                forSale && promoEnabled,
                                if (forSale && promoEnabled) parsedPromo else 0.0,
                                forSale && advanceEnabled,
                                advanceType,
                                if (forSale && advanceEnabled) parsedAdv else 0.0
                            )
                        } else {
                            onSaveFull?.invoke(
                                product?.id,
                                trimmedName,
                                qty,
                                min,
                                cost,
                                forSale,
                                resolvedSalePrice,
                                description.trim(),
                                category.trim(),
                                photoBase64,
                                showInBooking
                            )
                        }
                    } else {
                        onSave(product?.id, trimmedName, qty, min, cost)
                    }
                },
                enabled = !isProcessingPhoto,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_product_button"),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Text("Salvar Produto", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            if (product != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onDelete(product.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("delete_product_button"),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = RedSoft, contentColor = RedDanger),
                    border = null
                ) {
                    Text("Remover Produto", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }
        }
    }

    val cropSourceBitmap = pendingCropBitmap
    if (cropSourceBitmap != null) {
        ServicePhotoCropDialog(
            sourceBitmap = cropSourceBitmap,
            serviceTitle = name.ifBlank { "Produto" },
            onCancel = { pendingCropBitmap = null },
            onConfirmCrop = { zoom, panNormX, panNormY ->
                pendingCropBitmap = null
                scope.launch {
                    isProcessingPhoto = true
                    photoError = null
                    val encoded = withContext(Dispatchers.IO) {
                        val cropped = BusinessLogoUtils.cropBitmapTo4By3(
                            source = cropSourceBitmap,
                            zoom = zoom,
                            panNormX = panNormX,
                            panNormY = panNormY,
                            targetWidth = BusinessLogoUtils.SERVICE_PHOTO_MAX_WIDTH,
                            targetHeight = BusinessLogoUtils.SERVICE_PHOTO_MAX_HEIGHT
                        )
                        try {
                            BusinessLogoUtils.encodeBitmapToOptimizedBase64(
                                bitmap = cropped,
                                maxDimension = BusinessLogoUtils.SERVICE_PHOTO_MAX_WIDTH,
                                maxEncodedBytes = BusinessLogoUtils.THUMBNAIL_MAX_BYTES
                            )
                        } finally {
                            if (!cropped.isRecycled) cropped.recycle()
                        }
                    }
                    isProcessingPhoto = false
                    if (encoded.isNotBlank()) {
                        photoBase64 = encoded
                    } else {
                        photoError = "Não foi possível otimizar a foto recortada."
                    }
                }
            }
        )
    }
}
