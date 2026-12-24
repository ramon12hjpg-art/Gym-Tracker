package com.ramon.gymtracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ramon.gymtracker.AppContainer
import com.ramon.gymtracker.GymTrackerApp

/** Contenedor de dependencias desde un composable (para objetos de solo lectura como el catálogo). */
@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as GymTrackerApp).container

/** Crea un ViewModel con acceso al contenedor de dependencias y a los argumentos de navegación. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    crossinline create: (container: AppContainer, savedState: SavedStateHandle) -> VM,
): VM {
    val app = LocalContext.current.applicationContext as GymTrackerApp
    return viewModel(factory = viewModelFactory {
        initializer { create(app.container, createSavedStateHandle()) }
    })
}
