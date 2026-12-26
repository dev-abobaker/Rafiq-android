package com.abobakerahmed.rafiq.ui

/**
 * A page that can build its own content again where it stands, from the resources as they are now.
 *
 * The language and the display density are put on the window's resources without rebuilding the
 * window: a rebuild is what threw him back to the root of the settings screen, and it cost a black
 * frame and a jitter as well. So the resources change in place and every page that is on the stack
 * says how to build itself again, keeping its place and its scroll.
 */
interface PageRebuild {
    fun rebuildPage()
}
