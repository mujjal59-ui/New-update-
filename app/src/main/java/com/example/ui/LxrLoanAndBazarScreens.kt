package com.example.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.example.service.LoanDirection
import com.example.service.LoanEntry
import com.example.service.LxrLoanTrackerStore
import com.example.service.LxrMessBazarStore
import kotlin.math.roundToLong

@Composable
fun LoanTrackerScreen(
  back: () -> Unit,
  onNavigate: (String) -> Unit = {},
) {
  val ctx = LocalContext.current
  val summary by LxrLoanTrackerStore.summary.collectAsState()
  var filter by remember { mutableStateOf("ALL") }
  var showAddDialog by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { LxrLoanTrackerStore.refresh(ctx) }

  val filtered =
    remember(summary, filter) {
      when (filter) {
        "LENT" -> summary.entries.filter { it.direction == LoanDirection.I_LENT && !it.isSettled }
        "BORROWED" -> summary.entries.filter { it.direction == LoanDirection.I_BORROWED && !it.isSettled }
        "SETTLED" -> summary.entries.filter { it.isSettled }
        else -> summary.entries
      }
    }

  Scaffold(
    containerColor = Color.Transparent,
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = CYBER_CYAN,
        contentColor = Color.Black,
        modifier = Modifier.testTag("loan_add_button"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "নতুন হাওলাত যোগ করুন")
      }
    },
  ) { innerPad ->
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .background(FULL_BG_GRADIENT)
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(innerPad)
          .padding(16.dp)
          .testTag("loan_tracker_screen"),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp).testTag("loan_back_btn")) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরুন", tint = Color.White)
        }
        PremiumIconBadge(Icons.Filled.AccountBalanceWallet, "Loan Tracker", listOf(CYBER_GREEN, CYBER_CYAN), 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("হাওলাতের হিসাব", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          Text("পাওনা-দেনা, +৮৮ নম্বর ও হোয়াটসঅ্যাপ রিমাইন্ডার", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        }
        TextButton(onClick = { onNavigate("mess_bazar") }) {
          Text("মেস বাজার ➔", color = CYBER_AMBER, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }

      Spacer(Modifier.height(10.dp))
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(16.dp))
            .border(1.dp, CYBER_CYAN.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(horizontalAlignment = Alignment.Start) {
          Text("আমি পাব", color = Color(0xFFAAB4D0), fontSize = 11.sp)
          Text("৳${summary.theyOweMe.roundToLong()}", color = CYBER_GREEN, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text("আমি দেব", color = Color(0xFFAAB4D0), fontSize = 11.sp)
          Text("৳${summary.iOwe.roundToLong()}", color = CYBER_RED, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(horizontalAlignment = Alignment.End) {
          Text("নিট ব্যালেন্স", color = Color(0xFFAAB4D0), fontSize = 11.sp)
          val net = summary.netBalance.roundToLong()
          Text("${if (net >= 0) "+" else ""}৳$net", color = CYBER_CYAN, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
      }

      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        listOf("ALL" to "সব", "LENT" to "পাওনা", "BORROWED" to "দেনা", "SETTLED" to "পরিশোধিত").forEach { (k, lbl) ->
          FilterChip(
            selected = filter == k,
            onClick = { filter = k },
            label = { Text(lbl, fontSize = 11.sp) },
          )
        }
      }

      Spacer(Modifier.height(8.dp))
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
        if (filtered.isEmpty()) {
          item {
            Text(
              "কোনো হিসাব নেই। নিচের + বাটনে ট্যাপ করে নতুন হিসাব যোগ করুন।",
              color = Color(0xFFAAB4D0),
              fontSize = 13.sp,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
        items(filtered, key = { it.id }) { entry ->
          LoanEntryCard(
            entry = entry,
            onSettle = { LxrLoanTrackerStore.settleFull(ctx, entry.id) },
            onDelete = { LxrLoanTrackerStore.deleteLoan(ctx, entry.id) },
            onWhatsApp = {
              val uri = LxrLoanTrackerStore.buildWhatsAppReminderUri(entry)
              if (uri == null) {
                Toast.makeText(ctx, "সঠিক ফোন নম্বর দেওয়া নেই বস", Toast.LENGTH_SHORT).show()
              } else {
                runCatching {
                  ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure {
                  Toast.makeText(ctx, "WhatsApp খোলা যায়নি", Toast.LENGTH_SHORT).show()
                }
              }
            },
          )
        }
      }
    }
  }

  if (showAddDialog) {
    AddLoanDialog(
      onDismiss = { showAddDialog = false },
      onSave = { name, phone, dir, amt, note ->
        LxrLoanTrackerStore.addLoan(ctx, name, phone, dir, amt, 0L, note)
        showAddDialog = false
      },
    )
  }
}

@Composable
private fun LoanEntryCard(
  entry: LoanEntry,
  onSettle: () -> Unit,
  onDelete: () -> Unit,
  onWhatsApp: () -> Unit,
) {
  val accent = if (entry.direction == LoanDirection.I_LENT) CYBER_GREEN else CYBER_RED
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(CYBER_CARD, RoundedCornerShape(14.dp))
        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
        .padding(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(entry.personName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
          "${entry.direction.labelBn} ${if (entry.phoneNormalized.isNotBlank()) "• ${entry.phoneNormalized}" else ""}",
          color = Color(0xFFAAB4D0),
          fontSize = 11.sp,
        )
        if (entry.note.isNotBlank()) {
          Text("নোট: ${entry.note}", color = Color(0xFF8BE9FD), fontSize = 11.sp)
        }
      }
      Column(horizontalAlignment = Alignment.End) {
        Text(
          if (entry.isSettled) "পরিশোধিত ✓" else "বাকি: ৳${entry.remaining.roundToLong()}",
          color = if (entry.isSettled) CYBER_CYAN else accent,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 15.sp,
        )
        Text("মোট: ৳${entry.amount.roundToLong()}", color = Color(0xFFAAB4D0), fontSize = 10.sp)
      }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (!entry.isSettled) {
        OutlinedButton(onClick = onSettle, modifier = Modifier.height(40.dp)) {
          Text("পরিশোধ", color = CYBER_GREEN, fontSize = 11.sp)
        }
        if (entry.phoneNormalized.isNotBlank()) {
          OutlinedButton(onClick = onWhatsApp, modifier = Modifier.height(40.dp).testTag("loan_wa_button")) {
            Text("WhatsApp তাগাদা", color = CYBER_CYAN, fontSize = 11.sp)
          }
        }
      }
      Spacer(Modifier.weight(1f))
      IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = CYBER_RED)
      }
    }
  }
}

@Composable
private fun AddLoanDialog(
  onDismiss: () -> Unit,
  onSave: (String, String, LoanDirection, Double, String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var amount by remember { mutableStateOf("") }
  var note by remember { mutableStateOf("") }
  var dir by remember { mutableStateOf(LoanDirection.I_LENT) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = CYBER_SURFACE,
    title = { Text("নতুন হাওলাত যোগ করুন", color = Color.White, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          LoanDirection.entries.forEach { d ->
            FilterChip(
              selected = dir == d,
              onClick = { dir = d },
              label = { Text(d.labelBn, fontSize = 10.sp) },
            )
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("ব্যক্তির নাম") },
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth().testTag("loan_name_input"),
        )
        OutlinedTextField(
          value = phone,
          onValueChange = { phone = it },
          label = { Text("ফোন (যেমন 017... অটো +880)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = amount,
          onValueChange = { amount = it },
          label = { Text("টাকার পরিমাণ") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth().testTag("loan_amount_input"),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("নোট (ঐচ্ছিক)") },
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amt = amount.toDoubleOrNull() ?: 0.0
          if (name.isNotBlank() && amt > 0.0) onSave(name, phone, dir, amt, note)
        },
        colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
        modifier = Modifier.testTag("loan_save_confirm_btn"),
      ) {
        Text("সেভ করুন", color = Color.Black, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("বাতিল", color = Color.White) }
    },
  )
}

@Composable
fun MessBazarScreen(
  back: () -> Unit,
  onNavigate: (String) -> Unit = {},
) {
  val ctx = LocalContext.current
  val summary by LxrMessBazarStore.summary.collectAsState()
  var memberNameInput by remember { mutableStateOf("") }
  var showExpenseDialog by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { LxrMessBazarStore.refresh(ctx) }

  Scaffold(
    containerColor = Color.Transparent,
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showExpenseDialog = true },
        containerColor = CYBER_AMBER,
        contentColor = Color.Black,
        modifier = Modifier.testTag("mess_add_expense_btn"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "বাজার খরচ যোগ করুন")
      }
    },
  ) { innerPad ->
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .background(FULL_BG_GRADIENT)
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(innerPad)
          .padding(16.dp)
          .testTag("mess_bazar_screen"),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরুন", tint = Color.White)
        }
        PremiumIconBadge(Icons.Filled.ShoppingCart, "Mess Bazar", listOf(CYBER_AMBER, CYBER_RED), 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text("মেসের বাজারের হিসাব", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
          Text("মাথাপিছু গড় ও কে কাকে কত দেবে অটো সেটেলমেন্ট", color = Color(0xFFAAB4D0), fontSize = 11.sp)
        }
        IconButton(
          onClick = {
            val report = LxrMessBazarStore.buildShareReportText(summary)
            val sendIntent =
              Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, report)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(Intent.createChooser(sendIntent, "রিপোর্ট শেয়ার").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
          },
          modifier = Modifier.size(48.dp).testTag("mess_share_button"),
        ) {
          Icon(Icons.Filled.Share, contentDescription = "রিপোর্ট শেয়ার", tint = CYBER_CYAN)
        }
      }

      Spacer(Modifier.height(8.dp))
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(CYBER_CARD, RoundedCornerShape(16.dp))
            .border(1.dp, CYBER_AMBER.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text("মোট বাজার", color = Color(0xFFAAB4D0), fontSize = 11.sp)
          Text("৳${summary.totalSpent.roundToLong()}", color = CYBER_AMBER, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text("সদস্য", color = Color(0xFFAAB4D0), fontSize = 11.sp)
          Text("${summary.memberCount} জন", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Column(horizontalAlignment = Alignment.End) {
          Text("মাথাপিছু গড়", color = Color(0xFFAAB4D0), fontSize = 11.sp)
          Text("৳${summary.averageEach.roundToLong()}", color = CYBER_CYAN, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
      }

      Spacer(Modifier.height(8.dp))
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = memberNameInput,
          onValueChange = { memberNameInput = it },
          placeholder = { Text("নতুন সদস্যের নাম", color = Color.Gray) },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
          modifier = Modifier.weight(1f).testTag("mess_member_input"),
        )
        Button(
          onClick = {
            if (memberNameInput.isNotBlank()) {
              LxrMessBazarStore.addMember(ctx, memberNameInput)
              memberNameInput = ""
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_CYAN),
          modifier = Modifier.height(48.dp).testTag("mess_add_member_btn"),
        ) {
          Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = Color.Black)
          Spacer(Modifier.width(4.dp))
          Text("যোগ", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      }

      Spacer(Modifier.height(8.dp))
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
        if (summary.settlements.isNotEmpty()) {
          item {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .background(Color(0xFF0E212E), RoundedCornerShape(14.dp))
                  .border(1.dp, CYBER_GREEN.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                  .padding(12.dp),
            ) {
              Text("কে কাকে কত টাকা দেবে:", color = CYBER_GREEN, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Spacer(Modifier.height(4.dp))
              summary.settlements.forEach { t ->
                Text("• ${t.fromName} ➔ ${t.toName}: ৳${t.amount.roundToLong()}", color = Color.White, fontSize = 13.sp)
              }
            }
          }
        }

        items(summary.balances, key = { it.member.id }) { bal ->
          val diff = bal.netDiff.roundToLong()
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(CYBER_CARD, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f)) {
              Text(bal.member.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("মোট বাজার: ৳${bal.spent.roundToLong()}", color = Color(0xFFAAB4D0), fontSize = 11.sp)
            }
            Text(
              if (diff >= 0) "+৳$diff (পাবে)" else "৳$diff (দেবে)",
              color = if (diff >= 0) CYBER_GREEN else CYBER_RED,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            )
            IconButton(onClick = { LxrMessBazarStore.removeMember(ctx, bal.member.id) }, modifier = Modifier.size(40.dp)) {
              Icon(Icons.Filled.Delete, contentDescription = "সদস্য মুছুন", tint = Color.Gray, modifier = Modifier.size(18.dp))
            }
          }
        }

        if (summary.expenses.isNotEmpty()) {
          item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Text("সাম্প্রতিক বাজার এন্ট্রি", color = CYBER_CYAN, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
              TextButton(onClick = { LxrMessBazarStore.clearExpensesOnly(ctx) }) {
                Text("মাস রিসেট", color = CYBER_RED, fontSize = 11.sp)
              }
            }
          }
          items(summary.expenses, key = { it.id }) { exp ->
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .background(Color(0xFF140D2C), RoundedCornerShape(10.dp))
                  .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(Modifier.weight(1f)) {
                Text("${exp.memberName} • ${exp.itemNote}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
              }
              Text("৳${exp.amount.roundToLong()}", color = CYBER_AMBER, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              IconButton(onClick = { LxrMessBazarStore.deleteExpense(ctx, exp.id) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = CYBER_RED, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    }
  }

  if (showExpenseDialog) {
    var who by remember { mutableStateOf(summary.members.firstOrNull()?.name.orEmpty()) }
    var itemNote by remember { mutableStateOf("") }
    var amtText by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showExpenseDialog = false },
      containerColor = CYBER_SURFACE,
      title = { Text("বাজার খরচ যোগ করুন", color = Color.White, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = who,
            onValueChange = { who = it },
            label = { Text("সদস্যের নাম") },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
            modifier = Modifier.fillMaxWidth().testTag("mess_expense_member_input"),
          )
          OutlinedTextField(
            value = itemNote,
            onValueChange = { itemNote = it },
            label = { Text("কী বাজার (যেমন চাল/মাছ)") },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = amtText,
            onValueChange = { amtText = it },
            label = { Text("খরচের টাকা") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
            modifier = Modifier.fillMaxWidth().testTag("mess_expense_amount_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val a = amtText.toDoubleOrNull() ?: 0.0
            if (who.isNotBlank() && a > 0.0) {
              LxrMessBazarStore.addExpense(ctx, who, itemNote, a)
              showExpenseDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = CYBER_AMBER),
          modifier = Modifier.testTag("mess_expense_save_btn"),
        ) {
          Text("যুক্ত করুন", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text("বাতিল", color = Color.White) } },
    )
  }
}
