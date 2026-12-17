package org.fossify.home.models

/** The private space as the app drawer shows it: while [locked], none of its apps. */
data class PrivateSpace(val locked: Boolean, val apps: List<AppLauncher>)
