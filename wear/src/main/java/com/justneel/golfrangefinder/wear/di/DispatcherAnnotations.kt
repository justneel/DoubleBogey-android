package com.justneel.golfrangefinder.wear.di

import javax.inject.Qualifier

@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class IODispatcher

@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class DefaultDispatcher

/** A coroutine scope that lives as long as the app process. Work in it keeps running when the screen is off. */
@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class ApplicationScope
