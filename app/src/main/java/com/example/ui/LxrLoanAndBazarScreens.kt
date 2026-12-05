package com.example.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Store
import com.example.service.LoanDirection
import com.example.service.LoanRecord
import com.example.service.LxrUtilitiesRepository

@Composable
fun LoanTrackerPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  BackHandler(onBack = back)

  var loans by remember { mutableStateOf(LxrUtilitiesRepository.loadLoans(ctx)) }
  var direction by remember { mutableStateOf(LoanDirection.GAVE) }
  var personInput by remember { mutableStateOf("") }
  var amountInput by remember { mutableStateOf("") }
  var phoneInput by remember { mutableStateOf("") }
  var dueInput by remember { mutableStateOf("") }
  var partPayId by remember { mutableStateOf<String?>(null) }
  var partPayAmount by remember { mutableStateOf("") }

  fun reload() {
    loans = LxrUtilitiesRepository.loadLoans(ctx)
  }

  val totalReceivable =
    loans.filter { !it.isSettled && it.direction == LoanDirection.GAVE }.sumOf { it.remainingTaka }
  val totalPayable =
    loans.filter { !it.isSettled && it.direction == LoanDirection.TOOK }.sumOf { it.remainingTaka }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("loan_tracker_page")
        .background(FULL_BG_GRADIENT)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      SubPageTopBar(
        title = "হাওলাতের হিসাব (Loan Tracker)",
        icon = Icons.Filled.AccountBalanceWallet,
        iconColors = listOf(CYBER_GREEN, CYBER_CYAN),
        onBack = back,
        onNavigate = onNavigate,
      )
    }

    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
          modifier =
            Modifier
              .weight(1f)
              .background(Color(0xFF0A2420), RoundedCornerShape(14.dp))
              .border(1.dp, CYBER_GREEN.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
              .padding(12.dp),
        ) {
          Text("বাকি পাবো", color = CYBER_GREEN, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          Text(
            "${LxrUtilitiesRepository.formatTaka(totalReceivable)} টাকা",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
          )
        }
        Column(
          modifier =
            Modifier
              .weight(1f)
              .background(Color(0xFF280B1C), RoundedCornerShape(14.dp))
              .border(1.dp, CYBER_RED.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
              .padding(12.dp),
        ) {
          Text("দিতে হবে", color = CYBER_RED, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          Text(
            "${LxrUtilitiesRepository.formatTaka(totalPayable)} টাকা",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(16.dp))
            .border(1.dp, CYBER_CYAN.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("নতুন হাওলাত যোগ করুন", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LoanDirection.entries.forEach { d ->
            FilterChip(
              selected = direction == d,
              onClick = { direction = d },
              label = { Text(d.labelBn, fontSize = 12.sp) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = if (d == LoanDirection.GAVE) CYBER_GREEN else CYBER_RED,
                  selectedLabelColor = Color.Black,
                  labelColor = Color.White,
                ),
            )
          }
        }
        OutlinedTextField(
          value = personInput,
          onValueChange = { personInput = it },
          label = { Text("ব্যক্তির নাম (যেমন: রহিম)", color = Color(0xFFB7C4E0)) },
          modifier = Modifier.fillMaxWidth().testTag("loan_person_input"),
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = CYBER_CYAN,
              unfocusedBorderColor = Color(0xFF475073),
            ),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = { Text("টাকার পরিমাণ", color = Color(0xFFB7C4E0)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("loan_amount_input"),
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = CYBER_CYAN,
                unfocusedBorderColor = Color(0xFF475073),
              ),
          )
          OutlinedTextField(
            value = dueInput,
            onValueChange = { dueInput = it },
            label = { Text("পরিশোধের তারিখ", color = Color(0xFFB7C4E0)) },
            modifier = Modifier.weight(1f),
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = CYBER_CYAN,
                unfocusedBorderColor = Color(0xFF475073),
              ),
          )
        }
        OutlinedTextField(
          value = phoneInput,
          onValueChange = { phoneInput = it },
          label = { Text("মোবাইল নম্বর (BD +880 অটো ফরম্যাট)", color = Color(0xFFB7C4E0)) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          modifier = Modifier.fillMaxWidth().testTag("loan_phone_input"),
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = CYBER_CYAN,
              unfocusedBorderColor = Color(0xFF475073),
            ),
        )
        Button(
          onClick = {
            val amt = amountInput.trim().toDoubleOrNull()
            if (personInput.isBlank() || amt == null || amt <= 0.0) {
              Toast.makeText(ctx, "সঠিক নাম ও টাকার পরিমাণ লিখুন বস", Toast.LENGTH_SHORT).show()
              return@Button
            }
            LxrUtilitiesRepository.addLoan(
              c = ctx,
              person = personInput,
              direction = direction,
              amountTaka = amt,
              phone = phoneInput,
              dueDateLabel = dueInput,
            )
            personInput = ""
            amountInput = ""
            phoneInput = ""
            dueInput = ""
            reload()
          },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("loan_add_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, tint = Color.Black)
          Spacer(Modifier.width(6.dp))
          Text("হাওলাত সংরক্ষণ করুন", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    }

    if (loans.isEmpty()) {
      item {
        Text(
          "এখনো কোনো হাওলাত লেখা হয়নি বস। ভয়েসেও বলতে পারেন: 'রহিমকে ৫০০ টাকা হাওলাত দিলাম'।",
          color = Color(0xFFB7C4E0),
          fontSize = 13.sp,
          modifier = Modifier.padding(8.dp),
        )
      }
    }

    items(loans, key = { it.id }) { rec ->
      LoanRecordCard(
        rec = rec,
        isPartPaying = partPayId == rec.id,
        partPayAmount = partPayAmount,
        onPartPayAmountChange = { partPayAmount = it },
        onTogglePartPay = {
          partPayId = if (partPayId == rec.id) null else rec.id
          partPayAmount = ""
        },
        onConfirmPartPay = {
          val amt = partPayAmount.trim().toDoubleOrNull() ?: 0.0
          if (amt > 0.0) {
            LxrUtilitiesRepository.recordLoanPartPayment(ctx, rec.id, amt)
            partPayId = null
            partPayAmount = ""
            reload()
          }
        },
        onWhatsAppRemind = {
          val msg =
            LxrUtilitiesRepository.buildPoliteLoanReminderMessage(
              record = rec,
              ownerName = Store.ownerDisplayName(ctx),
            )
          val uri =
            LxrUtilitiesRepository.buildWhatsAppUri(
              rawPhone = rec.phone,
              message = msg,
              countryCode = Store.bdCountryCode(ctx),
            )
          runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
          }.onFailure {
            LxrUtilitiesRepository.copyToClipboard(ctx, "Loan Reminder", msg)
            Toast.makeText(ctx, "মেসেজটি ক্লিপবোর্ডে কপি করা হয়েছে বস", Toast.LENGTH_SHORT).show()
          }
        },
        onDelete = {
          LxrUtilitiesRepository.deleteLoan(ctx, rec.id)
          reload()
        },
      )
    }
  }
}

@Composable
private fun LoanRecordCard(
  rec: LoanRecord,
  isPartPaying: Boolean,
  partPayAmount: String,
  onPartPayAmountChange: (String) -> Unit,
  onTogglePartPay: () -> Unit,
  onConfirmPartPay: () -> Unit,
  onWhatsAppRemind: () -> Unit,
  onDelete: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(CYBER_CARD, RoundedCornerShape(14.dp))
        .border(
          1.dp,
          if (rec.isSettled) CYBER_GREEN.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.14f),
          RoundedCornerShape(14.dp),
        )
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(rec.person, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
          "${rec.direction.labelBn} • মোট ${LxrUtilitiesRepository.formatTaka(rec.amountTaka)} ৳ • বাকি ${LxrUtilitiesRepository.formatTaka(rec.remainingTaka)} ৳",
          color = if (rec.isSettled) CYBER_GREEN else CYBER_AMBER,
          fontSize = 12.sp,
        )
        if (rec.dueDateLabel.isNotBlank()) {
          Text("তারিখ: ${rec.dueDateLabel}", color = Color(0xFFB7C4E0), fontSize = 11.sp)
        }
      }
      IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = CYBER_RED)
      }
    }

    if (!rec.isSettled) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onTogglePartPay, modifier = Modifier.weight(1f).height(48.dp)) {
          Icon(Icons.Filled.Payments, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("আংশিক পরিশোধ", color = CYBER_CYAN, fontSize = 12.sp)
        }
        Button(
          onClick = onWhatsAppRemind,
          modifier = Modifier.weight(1f).height(48.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
        ) {
          Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("WhatsApp তাগাদা", color = Color.White, fontSize = 12.sp)
        }
      }
    } else {
      Text("সম্পূর্ণ পরিশোধিত ✓", color = CYBER_GREEN, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }

    if (isPartPaying) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = partPayAmount,
          onValueChange = onPartPayAmountChange,
          label = { Text("কত টাকা দিলেন/পেলেন?", color = Color(0xFFB7C4E0)) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.weight(1f),
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = CYBER_CYAN,
              unfocusedBorderColor = Color(0xFF475073),
            ),
        )
        Button(onClick = onConfirmPartPay, modifier = Modifier.height(48.dp)) { Text("সেভ") }
      }
    }
  }
}

@Composable
fun MessBazarPage(back: () -> Unit, onNavigate: (String) -> Unit) {
  val ctx = LocalContext.current
  BackHandler(onBack = back)

  var expenses by remember { mutableStateOf(LxrUtilitiesRepository.loadMessExpenses(ctx)) }
  var memberInput by remember { mutableStateOf("") }
  var itemInput by remember { mutableStateOf("") }
  var amountInput by remember { mutableStateOf("") }
  var closedSummary by remember { mutableStateOf<String?>(null) }

  fun reload() {
    expenses = LxrUtilitiesRepository.loadMessExpenses(ctx)
  }

  val totalAmount = expenses.sumOf { it.amountTaka }
  val memberTotals =
    remember(expenses) {
      expenses.groupBy { it.memberName }.mapValues { (_, items) -> items.sumOf { it.amountTaka } }
    }
  val settlements = remember(expenses) { LxrUtilitiesRepository.computeMessSettlements(expenses) }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("mess_bazar_page")
        .background(FULL_BG_GRADIENT)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      SubPageTopBar(
        title = "মেসের বাজারের হিসাব",
        icon = Icons.Filled.ShoppingCart,
        iconColors = listOf(CYBER_AMBER, CYBER_RED),
        onBack = back,
        onNavigate = onNavigate,
      )
    }

    item {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(16.dp))
            .border(1.dp, CYBER_AMBER.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "মোট বাজার: ${LxrUtilitiesRepository.formatTaka(totalAmount)} টাকা • সদস্য: ${memberTotals.size} জন",
          color = CYBER_AMBER,
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
        )
        OutlinedTextField(
          value = memberInput,
          onValueChange = { memberInput = it },
          label = { Text("সদস্যের নাম (যেমন: শাকিল)", color = Color(0xFFB7C4E0)) },
          modifier = Modifier.fillMaxWidth().testTag("mess_member_input"),
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = CYBER_CYAN,
              unfocusedBorderColor = Color(0xFF475073),
            ),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = itemInput,
            onValueChange = { itemInput = it },
            label = { Text("কী কিনেছে (ঐচ্ছিক)", color = Color(0xFFB7C4E0)) },
            modifier = Modifier.weight(1f),
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = CYBER_CYAN,
                unfocusedBorderColor = Color(0xFF475073),
              ),
          )
          OutlinedTextField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = { Text("টাকা", color = Color(0xFFB7C4E0)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("mess_amount_input"),
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = CYBER_CYAN,
                unfocusedBorderColor = Color(0xFF475073),
              ),
          )
        }
        Button(
          onClick = {
            val amt = amountInput.trim().toDoubleOrNull()
            if (memberInput.isBlank() || amt == null || amt <= 0.0) {
              Toast.makeText(ctx, "সদস্যের নাম ও টাকার অঙ্ক দিন বস", Toast.LENGTH_SHORT).show()
              return@Button
            }
            LxrUtilitiesRepository.addMessExpense(ctx, memberInput, itemInput, amt)
            memberInput = ""
            itemInput = ""
            amountInput = ""
            closedSummary = null
            reload()
          },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mess_add_btn"),
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_AMBER),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, tint = Color.Black)
          Spacer(Modifier.width(6.dp))
          Text("বাজার এন্ট্রি যোগ করুন", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }
    }

    if (settlements.isNotEmpty()) {
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(Color(0xFF0A1E36), RoundedCornerShape(14.dp))
              .border(1.dp, CYBER_CYAN.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
              .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text("কে কাকে কত দেবে (অটো হিসাব)", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          settlements.forEach { t ->
            Text(
              "• ${t.fromMember} ➔ ${t.toMember}: ${LxrUtilitiesRepository.formatTaka(t.amountTaka)} টাকা",
              color = Color.White,
              fontSize = 13.sp,
            )
          }
        }
      }
    }

    if (expenses.isNotEmpty()) {
      item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              val txt = LxrUtilitiesRepository.formatMessSummaryShareText(expenses)
              val uri = LxrUtilitiesRepository.buildWhatsAppUri("", txt)
              runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
              }.onFailure {
                LxrUtilitiesRepository.copyToClipboard(ctx, "Mess Bazar", txt)
                Toast.makeText(ctx, "মেস হিসাব ক্লিপবোর্ডে কপি হয়েছে", Toast.LENGTH_SHORT).show()
              }
            },
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Icon(Icons.Filled.Share, contentDescription = null, tint = CYBER_CYAN, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("হিসাব শেয়ার", color = CYBER_CYAN, fontSize = 12.sp)
          }
          Button(
            onClick = {
              closedSummary = LxrUtilitiesRepository.closeAndSettleMessPeriod(ctx)
              reload()
            },
            modifier = Modifier.weight(1f).height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CYBER_RED),
          ) {
            Text("বাজার ক্লোজ করুন", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    closedSummary?.let { summary ->
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(Color(0xFF0A241A), RoundedCornerShape(14.dp))
              .border(1.dp, CYBER_GREEN.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
              .padding(12.dp),
        ) {
          Text("সর্বশেষ ক্লোজ হওয়া হিসাব ✓", color = CYBER_GREEN, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Text(summary, color = Color.White, fontSize = 12.sp)
        }
      }
    }

    items(expenses, key = { it.id }) { e ->
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text("${e.memberName} • ${e.itemNote}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
          Text("${LxrUtilitiesRepository.formatTaka(e.amountTaka)} টাকা", color = CYBER_AMBER, fontSize = 12.sp)
        }
        IconButton(
          onClick = {
            LxrUtilitiesRepository.deleteMessExpense(ctx, e.id)
            reload()
          },
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = CYBER_RED)
        }
      }
    }
  }
}
