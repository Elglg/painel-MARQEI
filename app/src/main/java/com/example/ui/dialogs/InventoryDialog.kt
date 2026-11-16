package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Product
import com.example.ui.screens.EmptyBox
import com.example.ui.screens.formatMoney
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.parseFiniteDoubleOrDefault

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventorySheet(
    products: List<Product>,
    onDismiss: () -> Unit,
    onAddNewProduct: () -> Unit,
    onEditProduct: (Product) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                Text("Estoque de Produtos", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onAddNewProduct,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Text("+ Novo Produto", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                if (products.isEmpty()) {
                    EmptyBox("Estoque vazio", "Cadastre os produtos usados no atendimento para controlar a quantidade.")
                } else {
                    Column {
                        products.forEachIndexed { index, product ->
                            val isLow = product.qty <= product.minQty
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditProduct(product) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFEDEDF1)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(imageVector = Icons.Default.Inventory2, contentDescription = null, tint = Color(0xFF888890), modifier = Modifier.size(18.dp))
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

                            if (index < products.size - 1) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDialog(
    product: Product?,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, qty: Int, minQty: Int, cost: Double) -> Unit,
    onDelete: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(product) { mutableStateOf(product?.name ?: "") }
    var qtyStr by remember(product) { mutableStateOf((product?.qty ?: 0).toString()) }
    var minQtyStr by remember(product) { mutableStateOf((product?.minQty ?: 1).toString()) }
    var costStr by remember(product) {
        mutableStateOf(if (product != null) String.format(java.util.Locale.US, "%.2f", product.cost) else "")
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
            Text(
                text = if (product != null) "Editar produto" else "Novo produto",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(14.dp))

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
                label = { Text("Nome do produto") },
                placeholder = { Text("Ex: Base em gel, Esmalte, Acetona...") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = qtyStr,
                    onValueChange = { qtyStr = it },
                    label = { Text("Quantidade") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                    singleLine = true,
                    colors = standardTextFieldColors
                )

                OutlinedTextField(
                    value = minQtyStr,
                    onValueChange = { minQtyStr = it },
                    label = { Text("Estoque mínimo") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                    singleLine = true,
                    colors = standardTextFieldColors
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = costStr,
                onValueChange = { costStr = it },
                label = { Text("Custo unitário (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val qty = qtyStr.toIntOrNull() ?: 0
                    val min = minQtyStr.toIntOrNull() ?: 1
                    val cost = costStr.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    onSave(product?.id, name, qty, min, cost)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Text("Salvar Produto", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            if (product != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onDelete(product.id) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = RedSoft, contentColor = RedDanger),
                    border = null
                ) {
                    Text("Remover Produto", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }
        }
    }
}
