package com.example.carapp.ui.vehicle

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.carapp.domain.model.Car
import com.example.carapp.domain.model.ExpenseType
import com.example.carapp.domain.model.ServiceEntry
import com.example.carapp.domain.model.ServiceType
import com.example.carapp.domain.validation.ServiceDates
import com.example.carapp.ui.components.*
import com.example.carapp.ui.expenses.VehicleExpenseState
import com.example.carapp.ui.expenses.vehicleCosts
import com.example.carapp.ui.reminders.ReminderState
import com.example.carapp.ui.reminders.reminderContent
import com.example.carapp.ui.service.*
import com.example.carapp.ui.theme.CarAppTheme

private enum class VehicleSection(val title: String, val icon: CarAppIcon) {
    OVERVIEW("Przegląd", CarAppIcon.CAR), SERVICE("Serwis", CarAppIcon.SERVICE),
    COSTS("Koszty", CarAppIcon.COSTS), REMINDERS("Terminy", CarAppIcon.CALENDAR)
}

@Composable
fun VehicleScreen(car: Car, onBack: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier,
    serviceState: VehicleServiceState = VehicleServiceState(loading = false),
    onAddService: () -> Unit = {}, onRetryService: () -> Unit = {},
    onEditService: (ServiceEntry) -> Unit = {}, onDeleteService: (ServiceEntry) -> Unit = {},
    onOpenServiceCategory: (ServiceType) -> Unit = {},
    expenseState: VehicleExpenseState = VehicleExpenseState(loading = false),
    onAddExpense: () -> Unit = {}, onRetryExpense: () -> Unit = {},
    onOpenExpenseCategory: (ExpenseType) -> Unit = {},
    reminderState: ReminderState = ReminderState(loading = false), todayMillis: Long = ServiceDates.todayMillis(),
    onAddReminder: () -> Unit = {}, onRetryReminders: () -> Unit = {},
    onCompleteReminder: (String) -> Unit = {}, onMileage: () -> Unit = {}, onEdit: () -> Unit = {}, onObd: () -> Unit = {},
    active: Boolean = true) {
    val history = rememberTabHistory(car.id, VehicleSection.OVERVIEW)
    val section = history.current
    val lists = rememberSaveableStateHolder()
    var menuOpen by remember { mutableStateOf(false) }
    val back = { history.back(onBack) }
    BackHandler(enabled = active && !menuOpen, onBack = back)
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) {
                AppIcon(CarAppIcon.BACK, history.previous?.let { "Wróć: ${it.title}" } ?: "Powrót do garażu")
            }
            Text(
                if (section == VehicleSection.OVERVIEW) "Mój samochód" else "${car.brand} ${car.model}",
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box {
                IconButton(onClick = { menuOpen = true }) { AppIcon(CarAppIcon.MORE, "Akcje pojazdu") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Diagnostyka OBD-II") }, onClick = { menuOpen = false; onObd() })
                    DropdownMenuItem(text = { Text("Aktualizuj przebieg") }, onClick = { menuOpen = false; onMileage() })
                    DropdownMenuItem(text = { Text("Edytuj dane") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text("Usuń samochód", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() })
                }
            }
        }
        lists.SaveableStateProvider(section.name) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (section) {
                    VehicleSection.OVERVIEW -> vehicleOverview(car, serviceState, reminderState, expenseState, todayMillis, onMileage,
                        onService = { history.select(VehicleSection.SERVICE) },
                        onReminders = { history.select(VehicleSection.REMINDERS) },
                        onCosts = { history.select(VehicleSection.COSTS) },
                        onAddService = onAddService, onRetryService = onRetryService, onObd = onObd)
                    VehicleSection.SERVICE -> serviceHistory(serviceState, onAddService, onRetryService, onEditService, onDeleteService)
                    VehicleSection.COSTS -> vehicleCosts(
                        serviceState = serviceState,
                        expenseState = expenseState,
                        fuelSources = car.fuelSources,
                        onAddService = onAddService,
                        onRetryService = onRetryService,
                        onOpenServiceCategory = onOpenServiceCategory,
                        onAddExpense = onAddExpense,
                        onRetryExpense = onRetryExpense,
                        onOpenExpenseCategory = onOpenExpenseCategory
                    )
                    VehicleSection.REMINDERS -> reminderContent(reminderState, car, todayMillis, onAddReminder, onRetryReminders, onCompleteReminder)
                }
            }
        }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            windowInsets = WindowInsets(0, 0, 0, 0), tonalElevation = 0.dp) {
            VehicleSection.entries.forEach { destination ->
                NavigationBarItem(selected = section == destination, onClick = { history.select(destination) },
                    icon = { AppIcon(destination.icon, tint = if (section == destination) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                    label = { Text(destination.title, style = MaterialTheme.typography.labelSmall, maxLines = 2) })
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VehiclePreview() {
    CarAppTheme { Surface { VehicleScreen(Car(brand = "Toyota", model = "Corolla", year = 2020,
        mileage = 85000, registration = "WA 12345"), onBack = {}, onDelete = {}) } }
}
