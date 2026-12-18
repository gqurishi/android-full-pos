package net.orderweb.lite.feature.menu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.menu.Allergen
import net.orderweb.lite.data.menu.Category
import net.orderweb.lite.data.menu.CategoryColour
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.VatRate
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.Surface
import net.orderweb.lite.ui.components.Chip
import net.orderweb.lite.ui.components.DialogButtons
import net.orderweb.lite.ui.components.FieldLabel
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Scrim
import net.orderweb.lite.ui.components.Section
import net.orderweb.lite.ui.components.SwitchRow
import net.orderweb.lite.ui.components.Tag

private val Swatch = CategoryColour.entries.associateWith { Color(it.argb) }

/** Admin menu editor: categories on the left, the chosen category's items on the right. */
@Composable
fun MenuEditorContent(state: MenuEditorState, actions: MenuEditorActions, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            CategoryPane(state, actions, Modifier.width(320.dp).fillMaxHeight())
            ItemsPane(state, actions, Modifier.weight(1f).fillMaxHeight())
        }
        state.categoryEditor?.let { CategoryEditor(it, state.categories, actions) }
        state.itemEditor?.let { ItemEditor(it, state.categories, actions) }
    }
}

// ---------- Categories ----------

@Composable
private fun CategoryPane(state: MenuEditorState, actions: MenuEditorActions, modifier: Modifier) {
    Panel(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Categories", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = actions::addCategory) {
                Icon(Icons.Outlined.Add, null, tint = Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        HorizontalDivider(color = CardBorder)
        if (state.categories.isEmpty() && !state.loading) {
            Text("No categories yet. Add one to start your menu.", color = InkMuted, fontSize = 15.sp, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
            items(state.categories, key = { it.id }) { c ->
                val selected = c.id == state.selectedCategoryId && !state.searching
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (selected) AccentSoft else Color.Transparent)
                        .clickable { actions.selectCategory(c.id) }
                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(width = 6.dp, height = 38.dp).clip(CircleShape).background(Swatch.getValue(c.colour)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Ink, fontSize = 17.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.itemCount} item${if (c.itemCount == 1) "" else "s"}", color = InkMuted, fontSize = 13.sp)
                            if (!c.visible) {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Outlined.VisibilityOff, null, tint = InkMuted, modifier = Modifier.size(14.dp))
                                Text(" Hidden", color = InkMuted, fontSize = 13.sp)
                            }
                        }
                    }
                    IconButton(onClick = { actions.editCategory(c) }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit ${c.name}", tint = InkMuted, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

// ---------- Items ----------

@Composable
private fun ItemsPane(state: MenuEditorState, actions: MenuEditorActions, modifier: Modifier) {
    val category = state.selectedCategory
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.searching) "Search results" else category?.name ?: "Menu",
                    color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
                Text(
                    "${state.items.size} item${if (state.items.size == 1) "" else "s"}" +
                        if (category?.visible == false && !state.searching) " · hidden from the order screen" else "",
                    color = InkMuted, fontSize = 14.sp,
                )
            }
            OutlinedTextField(
                value = state.query,
                onValueChange = actions::search,
                placeholder = { Text("Search all items") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = if (state.query.isNotEmpty()) {
                    { IconButton(onClick = { actions.search("") }) { Icon(Icons.Outlined.Close, "Clear search") } }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.width(300.dp),
            )
            Spacer(Modifier.width(14.dp))
            Button(
                onClick = actions::addItem,
                enabled = category != null,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
                modifier = Modifier.height(56.dp),
            ) {
                Icon(Icons.Outlined.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("Add item", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Panel(Modifier.fillMaxSize()) {
            if (state.items.isEmpty()) {
                EmptyItems(state, category)
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.items, key = { it.id }) { item ->
                        ItemRow(item, state.categories.takeIf { state.searching }, actions)
                        HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyItems(state: MenuEditorState, category: Category?) {
    Column(Modifier.fillMaxSize().padding(40.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(80.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Restaurant, null, tint = Accent, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            when {
                state.searching -> "No items match \"${state.query.trim()}\""
                category == null -> "Add a category to start your menu"
                else -> "No items in ${category.name} yet"
            },
            color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
        )
        if (!state.searching && category != null) {
            Text("Tap Add item to add your first one.", color = InkMuted, fontSize = 15.sp)
        }
    }
}

@Composable
private fun ItemRow(item: MenuItem, categories: List<Category>?, actions: MenuEditorActions) {
    Row(
        Modifier.fillMaxWidth().clickable { actions.editItem(item) }.padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    color = if (item.available) Ink else InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (!item.available) {
                    Spacer(Modifier.width(10.dp))
                    Tag("Sold out", ErrorRed.copy(alpha = 0.1f), ErrorRed)
                }
            }
            val details = buildList {
                categories?.firstOrNull { it.id == item.categoryId }?.let { add(it.name) }
                if (item.description.isNotBlank()) add(item.description)
                if (item.optionGroups.isNotEmpty()) add("Options: " + item.optionGroups.joinToString(", ") { it.name })
            }
            if (details.isNotEmpty()) {
                Text(details.joinToString("  ·  "), color = InkMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.allergens.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Contains: " + item.allergens.sortedBy { it.ordinal }.joinToString(", ") { it.label },
                    color = Color(0xFFB45309), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Text(formatPence(item.pricePence), color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(24.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(
                checked = item.available,
                onCheckedChange = { actions.setAvailable(item, it) },
                colors = SwitchDefaults.colors(checkedTrackColor = Accent),
            )
            Text(if (item.available) "On sale" else "Off", color = InkMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Outlined.ChevronRight, null, tint = InkMuted)
    }
}

// ---------- Category editor ----------

@Composable
private fun CategoryEditor(draft: CategoryDraft, categories: List<Category>, actions: MenuEditorActions) {
    Scrim(onDismiss = actions::closeCategoryEditor, alignment = Alignment.Center) {
        Card(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(24.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Surface),
        ) {
            Column(Modifier.padding(28.dp)) {
                Text(if (draft.isNew) "New category" else "Edit category", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { actions.updateCategoryDraft(draft.copy(name = it, nameError = null)) },
                    label = { Text("Name, e.g. Coffee") },
                    isError = draft.nameError != null,
                    supportingText = draft.nameError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                FieldLabel("Colour")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CategoryColour.entries.forEach { colour ->
                        val chosen = colour == draft.colour
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(Swatch.getValue(colour))
                                .border(if (chosen) 3.dp else 0.dp, if (chosen) Ink else Color.Transparent, CircleShape)
                                .clickable { actions.updateCategoryDraft(draft.copy(colour = colour)) },
                            contentAlignment = Alignment.Center,
                        ) { if (chosen) Icon(Icons.Outlined.Check, "Selected", tint = Color.White) }
                    }
                }
                Spacer(Modifier.height(18.dp))
                SwitchRow(
                    "Show on order screen",
                    "Turn off to hide this category from staff without deleting it.",
                    draft.visible,
                ) { actions.updateCategoryDraft(draft.copy(visible = it)) }

                if (!draft.isNew) {
                    Spacer(Modifier.height(14.dp))
                    val index = categories.indexOfFirst { it.id == draft.id }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Position ${index + 1} of ${categories.size}", color = InkMuted, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { actions.moveCategory(-1) }, enabled = index > 0, shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Outlined.ArrowUpward, null, modifier = Modifier.size(18.dp)); Text(" Move up")
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { actions.moveCategory(1) }, enabled = index in 0 until categories.lastIndex, shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Outlined.ArrowDownward, null, modifier = Modifier.size(18.dp)); Text(" Move down")
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!draft.isNew) {
                        TextButton(onClick = actions::deleteCategory) {
                            Text(
                                if (draft.confirmDelete) "Tap again to delete ${draft.itemCount} item${if (draft.itemCount == 1) "" else "s"} too" else "Delete category",
                                color = ErrorRed, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    DialogButtons(onCancel = actions::closeCategoryEditor, onSave = actions::saveCategory)
                }
            }
        }
    }
}

// ---------- Item editor ----------

@Composable
private fun ItemEditor(draft: ItemDraft, categories: List<Category>, actions: MenuEditorActions) {
    val update = actions::updateItemDraft
    Scrim(onDismiss = actions::closeItemEditor, alignment = Alignment.CenterEnd) {
        Column(
            Modifier.fillMaxHeight().widthIn(max = 640.dp).fillMaxWidth()
                .background(Surface, RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (draft.isNew) "New item" else "Edit item", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = actions::closeItemEditor) { Icon(Icons.Outlined.Close, "Close") }
            }
            HorizontalDivider(color = CardBorder)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 20.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { update(draft.copy(name = it, nameError = null)) },
                        label = { Text("Item name") },
                        isError = draft.nameError != null,
                        supportingText = draft.nameError?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = draft.price,
                        onValueChange = { update(draft.copy(price = it, priceError = null)) },
                        label = { Text("Price") },
                        prefix = { Text("£") },
                        isError = draft.priceError != null,
                        supportingText = draft.priceError?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(160.dp),
                    )
                }
                OutlinedTextField(
                    value = draft.description,
                    onValueChange = { update(draft.copy(description = it)) },
                    label = { Text("Description (optional)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )

                Section("Category")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { c ->
                        Chip(c.name, c.id == draft.categoryId) { update(draft.copy(categoryId = c.id)) }
                    }
                }

                Section("VAT rate")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VatRate.entries.forEach { v -> Chip(v.label, v == draft.vat) { update(draft.copy(vat = v)) } }
                }

                Spacer(Modifier.height(14.dp))
                SwitchRow("On sale", "Turn off when sold out. Staff will see it greyed out.", draft.available) {
                    update(draft.copy(available = it))
                }

                Section("Allergens", "Tick everything this item contains.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Allergen.entries.forEach { a ->
                        val on = a in draft.allergens
                        Chip(a.label, on) { update(draft.copy(allergens = if (on) draft.allergens - a else draft.allergens + a)) }
                    }
                }

                Section("Options", "Choices staff pick when ordering, such as milk or size. Leave the price blank for no extra charge.")
                draft.groups.forEachIndexed { gi, group ->
                    GroupEditor(
                        group,
                        onChange = { g -> update(draft.copy(groups = draft.groups.toMutableList().also { it[gi] = g })) },
                        onRemove = { update(draft.copy(groups = draft.groups.filterIndexed { i, _ -> i != gi })) },
                    )
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedButton(onClick = { update(draft.copy(groups = draft.groups + GroupDraft())) }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Outlined.Add, null, tint = Accent)
                    Spacer(Modifier.width(6.dp))
                    Text("Add option group", color = Accent, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(20.dp))
            }
            HorizontalDivider(color = CardBorder)
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!draft.isNew) {
                    TextButton(onClick = actions::deleteItem) {
                        Text(if (draft.confirmDelete) "Tap again to delete" else "Delete item", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (draft.hasErrors) {
                    Text("Check the fields in red", color = ErrorRed, fontSize = 14.sp)
                    Spacer(Modifier.width(12.dp))
                }
                DialogButtons(onCancel = actions::closeItemEditor, onSave = actions::saveItem)
            }
        }
    }
}

@Composable
private fun GroupEditor(group: GroupDraft, onChange: (GroupDraft) -> Unit, onRemove: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, CardBorder, RoundedCornerShape(16.dp)).background(PageBackground.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = group.name,
                onValueChange = { onChange(group.copy(name = it, nameError = null)) },
                label = { Text("Group name, e.g. Milk") },
                isError = group.nameError != null,
                supportingText = group.nameError?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, "Remove group", tint = InkMuted) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Must choose one", group.required) { onChange(group.copy(required = !group.required)) }
            Chip("Can pick more than one", group.multiSelect) { onChange(group.copy(multiSelect = !group.multiSelect)) }
        }
        Spacer(Modifier.height(8.dp))
        group.options.forEachIndexed { oi, option ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = option.name,
                    onValueChange = { v -> onChange(group.copy(options = group.options.toMutableList().also { it[oi] = option.copy(name = v, nameError = null) }, optionsError = null)) },
                    placeholder = { Text("Choice, e.g. Oat") },
                    isError = option.nameError != null,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = option.price,
                    onValueChange = { v -> onChange(group.copy(options = group.options.toMutableList().also { it[oi] = option.copy(price = v, priceError = null) })) },
                    placeholder = { Text("0.00") },
                    prefix = { Text("+£") },
                    isError = option.priceError != null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(140.dp),
                )
                IconButton(onClick = { onChange(group.copy(options = group.options.filterIndexed { i, _ -> i != oi })) }, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Outlined.Close, "Remove choice", tint = InkMuted)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        group.optionsError?.let { Text(it, color = ErrorRed, fontSize = 13.sp) }
        TextButton(onClick = { onChange(group.copy(options = group.options + OptionDraft(), optionsError = null)) }) {
            Icon(Icons.Outlined.Add, null, tint = Accent, modifier = Modifier.size(18.dp))
            Text(" Add choice", color = Accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

