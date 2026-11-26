package com.semantica.cilog2

import android.app.Application
import com.facebook.react.PackageList
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import com.facebook.react.ReactNativeApplicationEntryPoint.loadReactNative
import com.facebook.react.defaults.DefaultReactHost.getDefaultReactHost
import com.facebook.react.modules.network.NetworkingModule

class MainApplication : Application(), ReactApplication {

  override val reactHost: ReactHost by lazy {
    getDefaultReactHost(
      context = applicationContext,
      packageList =
        PackageList(this).packages.apply {
          // Packages that cannot be autolinked yet can be added manually here, for example:
          // add(MyReactNativePackage())
        },
    )
  }

  override fun onCreate() {
    super.onCreate()
    // Solo las peticiones de JS (axios): el motivo completo del fallo y la fase en que se cortó llegan al reporte.
    NetworkingModule.setCustomClientBuilder {
      it.addInterceptor(CausaDeRed()).eventListenerFactory { FasesDeRed() }
    }
    loadReactNative(this)
  }
}
