package com.example.freemusic.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** 内置示例曲库，作为在线曲库不可用时的兜底实现。 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class FallbackCatalog
