<!-- Formatted by https://github.com/quilicicf/markdown-formatter -->

# Changelog

<!-- TOC START -->

* [1.3.1](#131)
* [~~1.3.0~~](#130)
* [1.2.0](#120)
* [1.1.0](#110)
* [~~1.0.2~~](#102)
* [~~1.0.1~~](#101)
* [1.0.0](#100)

<!-- TOC END -->

## 1.3.1

* __Improvements__
  * Document release process
* __Bug__
  * Fix release

## ~~1.3.0~~

> Broken version

* __Improvements__
  * Profile-gated modules now appear only once
  * The graph is now the same, whatever the combination of active profiles
  * Profile-gated dependencies are now represented with a dashed arrow.
  * Modules that are gated behind multiple profiles now display in a separate subgraph instead of appearing in one of the activating profiles'
  * Dependencies upgrades (all of them)
* __Bugs__
  * Parent pom properties don't break on projects with profile-gated modules where the property's value is used for dependency resolution anymore
  * Tests now run on MicroSlop™ Windows

## 1.2.0

* __Improvements__
  * Add missing line breaks between comments

## 1.1.0

* __Improvements__
  * Deliver sources
* __Bugs__
  * Fix broken release

## ~~1.0.2~~

> Broken version

* __Bugs__
  * Fix broken release
  * Add documentation to plug execution to lifecycle

## ~~1.0.1~~

> Broken version

* __Bugs__
  * Fix integration test
  * Fix bug that crashed the mojo for projects with BOMs
* __Improvements__
  * Upgrade all libs

## 1.0.0

Initial version
