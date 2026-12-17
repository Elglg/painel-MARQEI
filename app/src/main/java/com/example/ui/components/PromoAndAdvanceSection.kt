package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ServiceItem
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
import com.example.util.parseFiniteDoubleOrDefault
import kotlin.math.roundToInt

@Composable
fun PromoAndAdvanceSection(
    tagPrefix: String,
    regularPrice: Double,
    promoEnabled: Boolean,
    onPromoEnabledChange: (Boolean) -> Unit,
    promoPriceText: String,
    onPromoPriceTextChange: (String) -> Unit,
    advanceEnabled: Boolean,
    onAdvanceEnabledChange: (Boolean) -> Unit,
    advanceType: String,
    onAdvanceTypeChange: (String) -> Unit,
    advanceValueText: String,
    onAdvanceValueTextChange: (String) -> Unit,
    itemKindLabel: String = "serviço"
) {
    val safeRegular = if (regularPrice.isFinite()) regularPrice.coerceAtLeast(0.0) else 0.0
    val parsedPromo = promoPriceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
    val isPromoValid = promoEnabled && safeRegular > 0.0 && parsedPromo > 0.0 && parsedPromo < safeRegular
    val effectivePrice = if (isPromoValid) parsedPromo else safeRegular

    val parsedAdvance = advanceValueText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
    val isPercent = advanceType.equals(ServiceItem.ADVANCE_TYPE_PERCENT, ignoreCase = true)
    val computedDeposit = if (advanceEnabled && effectivePrice > 0.0 && parsedAdvance > 0.0) {
        if (isPercent) {
            val pct = parsedAdvance.coerceIn(0.0, 100.0)
            kotlin.math.round(effectivePrice * (pct / 100.0) * 100.0) / 100.0
        } else {
            kotlin.math.round(parsedAdvance.coerceAtMost(effectivePrice) * 100.0) / 100.0
        }
    } else {
        0.0
    }
    val remainingValue = (effectivePrice - computedDeposit).coerceAtLeast(0.0)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = OrangePrimary,
        unfocusedLabelColor = TextSoft,
        focusedBorderColor = OrangePrimary,
        unfocusedBorderColor = AppBorder
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Card 1: Preço promocional
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.dp,
                    color = if (promoEnabled) OrangePrimary.copy(alpha = 0.55f) else AppBorder,
                    shape = RoundedCornerShape(14.dp)
                )
                .background(if (promoEnabled) Color(0xFFFFFBF6) else Color.White)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("${tagPrefix}_promo_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Preço promocional",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Destaque na sua página, com o preço antigo riscado.",
                        fontSize = 12.sp,
                        color = TextSoft,
                        lineHeight = 16.sp
                    )
                }
                Switch(
                    checked = promoEnabled,
                    onCheckedChange = onPromoEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = OrangePrimary,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = Color(0xFFB5B5C0)
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_promo_switch")
                )
            }

            AnimatedVisibility(visible = promoEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = promoPriceText,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*([.,]\\d{0,2})?$"))) {
                                onPromoPriceTextChange(input)
                            }
                        },
                        label = { Text("Preço promocional (R$) *") },
                        placeholder = { Text("0,00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(11.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${tagPrefix}_promo_price_input")
                    )

                    when {
                        safeRegular <= 0.0 -> {
                            Text(
                                text = "Informe primeiro o preço normal do $itemKindLabel acima.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RedDanger,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RedSoft)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        parsedPromo <= 0.0 -> {
                            Text(
                                text = "Digite o valor promocional menor que ${formatMoney(safeRegular)}.",
                                fontSize = 11.5.sp,
                                color = TextSoft
                            )
                        }
                        parsedPromo >= safeRegular -> {
                            Text(
                                text = "O preço promocional deve ser menor que ${formatMoney(safeRegular)}.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RedDanger,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RedSoft)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        else -> {
                            val discountPct = (((safeRegular - parsedPromo) / safeRegular) * 100.0).roundToInt().coerceIn(1, 99)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(GreenSoft)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatMoney(safeRegular),
                                    fontSize = 12.sp,
                                    color = TextSoft,
                                    textDecoration = TextDecoration.LineThrough
                                )
                                Text(
                                    text = formatMoney(parsedPromo),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GreenSuccess
                                )
                                Text(
                                    text = "-$discountPct% na vitrine",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GreenSuccess
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card 2: Pagamento antecipado por PIX
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.dp,
                    color = if (advanceEnabled) OrangePrimary.copy(alpha = 0.55f) else AppBorder,
                    shape = RoundedCornerShape(14.dp)
                )
                .background(if (advanceEnabled) Color(0xFFFFFBF6) else Color.White)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("${tagPrefix}_advance_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Pagamento antecipado",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Cobre um valor por PIX ao agendar e reduza faltas.",
                        fontSize = 12.sp,
                        color = TextSoft,
                        lineHeight = 16.sp
                    )
                }
                Switch(
                    checked = advanceEnabled,
                    onCheckedChange = onAdvanceEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = OrangePrimary,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = Color(0xFFB5B5C0)
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_advance_switch")
                )
            }

            AnimatedVisibility(visible = advanceEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdvanceTypeChip(
                            label = "Valor fixo (R$)",
                            selected = !isPercent,
                            onClick = { onAdvanceTypeChange(ServiceItem.ADVANCE_TYPE_FIXED) },
                            testTag = "${tagPrefix}_advance_type_fixed",
                            modifier = Modifier.weight(1f)
                        )
                        AdvanceTypeChip(
                            label = "Porcentagem (%)",
                            selected = isPercent,
                            onClick = { onAdvanceTypeChange(ServiceItem.ADVANCE_TYPE_PERCENT) },
                            testTag = "${tagPrefix}_advance_type_percent",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = advanceValueText,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*([.,]\\d{0,2})?$"))) {
                                onAdvanceValueTextChange(input)
                            }
                        },
                        label = {
                            Text(if (isPercent) "Porcentagem do sinal (%) *" else "Valor do sinal (R$) *")
                        },
                        placeholder = { Text(if (isPercent) "Ex: 30" else "Ex: 25,00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(11.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${tagPrefix}_advance_value_input")
                    )

                    when {
                        effectivePrice <= 0.0 -> {
                            Text(
                                text = "Informe o preço do $itemKindLabel para calcular o sinal.",
                                fontSize = 11.5.sp,
                                color = TextSoft
                            )
                        }
                        parsedAdvance <= 0.0 -> {
                            Text(
                                text = if (isPercent) {
                                    "Informe entre 1% e 100% do valor."
                                } else {
                                    "Informe um valor de sinal até ${formatMoney(effectivePrice)}."
                                },
                                fontSize = 11.5.sp,
                                color = TextSoft
                            )
                        }
                        isPercent && parsedAdvance > 100.0 -> {
                            Text(
                                text = "A porcentagem deve ficar entre 1% e 100%.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RedDanger,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RedSoft)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        !isPercent && parsedAdvance > effectivePrice -> {
                            Text(
                                text = "O sinal fixo não pode ultrapassar ${formatMoney(effectivePrice)}.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RedDanger,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RedSoft)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(OrangeSoft.copy(alpha = 0.7f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Sinal PIX ao pedir: ${formatMoney(computedDeposit)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OrangeDeep
                                )
                                Text(
                                    text = if (remainingValue > 0.009) {
                                        "Restante no atendimento: ${formatMoney(remainingValue)}"
                                    } else {
                                        "Pagamento integral antecipado no pedido."
                                    },
                                    fontSize = 11.5.sp,
                                    color = TextPrimary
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
private fun AdvanceTypeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) OrangePrimary else Color(0xFFF6F6F8))
            .border(
                width = 1.dp,
                color = if (selected) OrangePrimary else AppBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PromoBadgePill(
    modifier: Modifier = Modifier,
    text: String = "PROMOÇÃO"
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(GreenSoft)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = GreenSuccess
        )
    }
}

@Composable
fun AdvanceDepositPill(
    label: String,
    modifier: Modifier = Modifier
) {
    if (label.isBlank()) return
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFFE0F2FE))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0369A1),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
