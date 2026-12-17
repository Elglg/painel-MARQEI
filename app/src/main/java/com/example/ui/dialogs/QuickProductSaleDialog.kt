package com.example.ui.dialogs

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.Client
import com.example.data.model.Product
import com.example.ui.components.PromoBadgePill
import com.example.ui.screens.EmptyBox
import com.example.ui.screens.formatMoney
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BusinessLogoUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickProductSaleDialog(
    products: List<Product>,
    clients: List<Client>,
    onDismiss: () -> Unit,
    onConfirmSale: (items: List<AppointmentProductEntry>, clientId: String?, paymentMethod: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val saleProducts = remember(products) {
        products
            .filter { it.forSale }
            .sortedWith(
                compareByDescending<Product> { it.qty > 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() }
            )
    }
    val activeClients = remember(clients) {
        clients.filter { !it.archived }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }

    val quantities = remember { mutableStateMapOf<String, Int>() }
    var selectedClient by remember { mutableStateOf<Client?>(null) }
    var showClientSelector by remember { mutableStateOf(false) }
    var paymentMethod by remember { mutableStateOf("Pix") }

    val selectedEntries = saleProducts.mapNotNull { prod ->
        val q = (quantities[prod.id] ?: 0).coerceIn(0, prod.qty.coerceAtLeast(0))
        if (q > 0) {
            AppointmentProductEntry(
                productId = prod.id,
                name = prod.name.trim(),
                unitPrice = prod.effectivePrice(),
                qty = q
            )
        } else {
            null
        }
    }
    val totalUnits = selectedEntries.sumOf { it.qty }
    val totalValue = selectedEntries.sumOf { it.lineTotal }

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
                .testTag("quick_product_sale_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingBag,
                            contentDescription = null,
                            tint = OrangeDeep
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Venda rápida de produtos",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Baixa o estoque e lança no Financeiro na hora",
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar", tint = TextSoft)
                }
            }

            if (saleProducts.isEmpty()) {
                EmptyBox(
                    title = "Nenhum produto para venda",
                    subtitle = "Cadastre produtos na aba \"Para Vender\" para registrar vendas rápidas no balcão."
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    saleProducts.forEach { product ->
                        val selectedQty = (quantities[product.id] ?: 0).coerceIn(0, product.qty.coerceAtLeast(0))
                        val outOfStock = product.qty <= 0
                        val thumb = remember(product.photoBase64) {
                            if (product.photoBase64.isBlank()) null
                            else BusinessLogoUtils.decodeBase64ToImageBitmap(product.photoBase64)
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_sale_product_row_${product.id}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedQty > 0) Color(0xFFFFFBF5) else Color.White
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (selectedQty > 0) OrangePrimary else AppBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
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
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = product.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (product.hasActivePromo()) {
                                            PromoBadgePill()
                                        }
                                    }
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
                                            text = "${formatMoney(product.effectivePrice())} · ${if (outOfStock) "Esgotado" else "${product.qty} disp."}",
                                            fontSize = 12.sp,
                                            color = if (outOfStock) RedDanger else if (product.hasActivePromo()) GreenSuccess else TextSoft,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                if (outOfStock) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(RedSoft)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "ESGOTADO",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = RedDanger
                                        )
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (selectedQty > 0) OrangeSoft else Color(0xFFF3F4F6))
                                                .clickable(enabled = selectedQty > 0) {
                                                    val next = (selectedQty - 1).coerceAtLeast(0)
                                                    if (next == 0) quantities.remove(product.id) else quantities[product.id] = next
                                                }
                                                .testTag("quick_sale_dec_${product.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Remove,
                                                contentDescription = "Diminuir ${product.name}",
                                                tint = if (selectedQty > 0) OrangeDeep else TextSoft,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        Text(
                                            text = "$selectedQty",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )

                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (selectedQty < product.qty) OrangePrimary else Color(0xFFF3F4F6))
                                                .clickable(enabled = selectedQty < product.qty) {
                                                    val next = (selectedQty + 1).coerceAtMost(product.qty)
                                                    quantities[product.id] = next
                                                }
                                                .testTag("quick_sale_inc_${product.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "Adicionar ${product.name}",
                                                tint = if (selectedQty < product.qty) Color.White else TextSoft,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Cliente opcional
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Cliente (opcional)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .clickable { showClientSelector = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("quick_sale_client_selector"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = selectedClient?.name ?: "Cliente avulso (sem cadastro)",
                            fontSize = 14.sp,
                            color = if (selectedClient != null) TextPrimary else TextSoft,
                            fontWeight = if (selectedClient != null) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedClient != null) {
                            IconButton(
                                onClick = { selectedClient = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Limpar cliente selecionado",
                                    tint = TextSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Selecionar cliente",
                                tint = TextSoft
                            )
                        }
                    }
                }

                // Forma de pagamento
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Forma de pagamento",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Pix", "Dinheiro", "Cartão").forEach { method ->
                            val selected = paymentMethod == method
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) OrangePrimary else Color(0xFFF3F4F6))
                                    .clickable { paymentMethod = method }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("quick_sale_payment_$method"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = method,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (selected) Color.White else TextPrimary
                                )
                            }
                        }
                    }
                }

                // Resumo e confirmar
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFAF5)),
                    border = BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "$totalUnits item(ns) selecionado(s)",
                                fontSize = 12.sp,
                                color = TextSoft
                            )
                            Text(
                                text = "Total da venda",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = formatMoney(totalValue),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = OrangeDeep,
                            modifier = Modifier.testTag("quick_sale_total_text")
                        )
                    }
                }

                Button(
                    onClick = {
                        if (selectedEntries.isEmpty()) {
                            Toast.makeText(context, "Selecione pelo menos 1 produto", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onConfirmSale(selectedEntries, selectedClient?.id, paymentMethod)
                    },
                    enabled = selectedEntries.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("confirm_quick_sale_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text(
                        text = if (selectedEntries.isEmpty()) "Selecione produtos para vender" else "Confirmar venda · ${formatMoney(totalValue)}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = Color.White
                    )
                }
            }
        }
    }

    if (showClientSelector) {
        FullScreenClientSelectorDialog(
            clients = activeClients,
            selectedClient = selectedClient,
            onClientSelected = { client ->
                selectedClient = client
                showClientSelector = false
            },
            onDismiss = { showClientSelector = false },
            onAddNewClient = { showClientSelector = false }
        )
    }
}
