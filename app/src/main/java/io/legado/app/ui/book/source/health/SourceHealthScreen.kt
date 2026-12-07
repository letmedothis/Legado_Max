package io.legado.app.ui.book.source.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.legado.app.R
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppPageTopBar
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.navigationBarBottomInset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceHealthScreen(
    viewModel: SourceHealthViewModel,
    onBackClick: () -> Unit,
    onEvent: (SourceHealthEvent) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect(onEvent)
        }
    }

    AppScaffold(
        topBar = {
            AppPageTopBar(
                title = stringResource(R.string.source_health_title),
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = viewModel::requestClear) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.source_health_clear),
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                state.errorMessage != null -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = viewModel::retry) {
                        Text(stringResource(R.string.retry))
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = AppDimens.screenPadding,
                            end = AppDimens.screenPadding,
                            top = AppDimens.cardSpacing,
                            bottom = AppDimens.screenPadding + navigationBarBottomInset,
                        ),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.cardSpacing),
                    ) {
                        item(key = "search") {
                            OutlinedTextField(
                                value = state.query,
                                onValueChange = viewModel::setQuery,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(stringResource(R.string.source_health_search_hint)) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (state.query.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.setQuery("") }) {
                                            Icon(
                                                Icons.Default.Clear,
                                                contentDescription = stringResource(R.string.clear),
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                            )
                        }
                        if (state.items.isEmpty()) {
                            item(key = "empty") {
                                Text(
                                    text = stringResource(R.string.source_health_empty),
                                    modifier = Modifier.padding(AppDimens.screenPadding),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        } else {
                            items(state.items, key = { it.sourceUrl }) { item ->
                                SourceHealthCard(
                                    item = item,
                                    onClick = { viewModel.openSource(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showClearConfirm) {
        AlertDialog(
            modifier = Modifier.eInkGrayscale(),
            onDismissRequest = viewModel::dismissClear,
            title = { Text(stringResource(R.string.source_health_clear)) },
            text = { Text(stringResource(R.string.source_health_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmClear) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissClear) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
