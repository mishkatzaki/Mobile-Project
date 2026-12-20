package com.assignmentplanner.presentation.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.view.LayoutInflater
import android.widget.TextView
import androidx.compose.ui.viewinterop.AndroidView
import com.assignmentplanner.R
import com.assignmentplanner.presentation.flutter.openCourses
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.platform.LocalContext
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToAdd: () -> Unit,
    onNavigateToCourse: () -> Unit,
    onNavigateToDetails: (Long) -> Unit,
    onAssistant: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val statusFilter = uiState.statusFilter
    val courseFilter = uiState.courseFilter
    val sortOption = uiState.sortOption
    val assignmentItems = uiState.items
    val context = LocalContext.current
    val allAssignments by viewModel.allAssignments.collectAsStateWithLifecycle()
    var showCourseMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Assignment Planner") },
                actions = {
                    TextButton(onClick = onAssistant) { Text("Assistant") }
                    IconButton(onClick = {
                        openProgress(context, uiState.availableCourses, allAssignments)
                    }) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "My Progress")
                    }
                    IconButton(onClick = { openCourses(context) }) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.List, contentDescription = "Courses")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNavigateToAdd) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Add Assignment")
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = statusFilter == StatusFilter.ALL,
                        onClick = { viewModel.setStatusFilter(StatusFilter.ALL) },
                        label = { Text("All") }
                    )
                    FilterChip(
                        selected = statusFilter == StatusFilter.PENDING,
                        onClick = { viewModel.setStatusFilter(StatusFilter.PENDING) },
                        label = { Text("Pending") }
                    )
                    FilterChip(
                        selected = statusFilter == StatusFilter.COMPLETED,
                        onClick = { viewModel.setStatusFilter(StatusFilter.COMPLETED) },
                        label = { Text("Completed") }
                    )
                }
                
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        TextButton(onClick = { showCourseMenu = true }) {
                            Text(courseFilter?.name ?: "All Courses")
                        }
                        DropdownMenu(
                            expanded = showCourseMenu,
                            onDismissRequest = { showCourseMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Courses") },
                                onClick = { 
                                    viewModel.setCourseFilter(null)
                                    showCourseMenu = false
                                }
                            )
                            uiState.availableCourses.forEach { course ->
                                DropdownMenuItem(
                                    text = { Text(course.name) },
                                    onClick = {
                                        viewModel.setCourseFilter(course.id)
                                        showCourseMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        TextButton(onClick = { showSortMenu = true }) {
                            Text("Sort: ${sortOption.label}")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        viewModel.setSortOption(option)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (assignmentItems.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            LayoutInflater.from(ctx).inflate(R.layout.view_empty_state, null)
                        },
                        update = { view ->
                            view.findViewById<TextView>(R.id.emptyMessage).text =
                                if (uiState.hasAnyAssignments) {
                                    "No assignments match these filters."
                                } else {
                                    "No assignments yet.\nTap + to add a new one."
                                }
                        }
                    )
                    if (uiState.hasAnyAssignments && uiState.isFiltered) {
                        TextButton(onClick = viewModel::clearFilters) {
                            Text("Clear filters")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(assignmentItems, key = { it.assignment.id }) { item ->
                        AssignmentCard(
                            assignment = item.assignment,
                            courseName = item.courseName,
                            onClick = { onNavigateToDetails(item.assignment.id) }
                        )
                    }
                }
            }
        }
    }
}
