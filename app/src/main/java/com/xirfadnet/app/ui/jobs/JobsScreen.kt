package com.xirfadnet.app.ui.jobs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.xirfadnet.app.R
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.JobCard
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.PagedList
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.currentLanguage

@Composable
fun PageTitle(title: String, subtitle: String? = null) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun JobsScreen(onJob: (String) -> Unit, viewModel: JobsViewModel = hiltViewModel()) {
    val items = viewModel.jobs.collectAsLazyPagingItems()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    PagedList(
        items = items,
        total = total,
        key = { it.id },
        header = {
            item { PageTitle(stringResource(R.string.jobs_title), stringResource(R.string.jobs_subtitle)) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = viewModel::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.jobs_searchPlaceholder)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = if (query.isNotEmpty()) {
                            { IconButton(onClick = { viewModel.setQuery("") }) { Icon(Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.filters_clear)) } }
                        } else {
                            null
                        },
                        shape = MaterialTheme.shapes.medium,
                    )
                    TradePicker(ref.trades, filter.tradeId, viewModel::setTrade, lang, Modifier.fillMaxWidth())
                    LocationPicker(ref.locations, filter.locationId, viewModel::setLocation, lang, Modifier.fillMaxWidth())
                    Picker(
                        label = stringResource(R.string.filters_payType),
                        options = listOf(
                            PickerOption<PayType?>(null, stringResource(R.string.filters_anyPay)),
                            PickerOption<PayType?>(PayType.Daily, stringResource(R.string.jobs_payDaily)),
                            PickerOption<PayType?>(PayType.Fixed, stringResource(R.string.jobs_payFixed)),
                        ),
                        selected = filter.pay,
                        onSelect = viewModel::setPay,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (filter.isActive || query.isNotBlank()) {
                        TextButton(onClick = viewModel::clear) {
                            Icon(Icons.Outlined.Close, contentDescription = null)
                            Text(stringResource(R.string.filters_clear))
                        }
                    }
                }
            }
        },
        empty = {
            EmptyState(
                stringResource(R.string.jobs_empty),
                icon = Icons.Outlined.WorkOutline,
                description = stringResource(if (filter.isActive) R.string.filters_tryOther else R.string.jobs_emptyText),
                action = if (filter.isActive) {
                    { OutlinedButton(onClick = viewModel::clear) { Text(stringResource(R.string.filters_clear)) } }
                } else {
                    null
                },
            )
        },
    ) { job -> JobCard(job, ref, onClick = { onJob(job.id) }) }
}
