ThisBuild / scalaVersion := "3.7.3"
ThisBuild / organization := "dev.veriqen"
ThisBuild / version := "0.1.0-dev"

lazy val root = (project in file("."))
  .settings(
    name := "veriqen",
    Compile / unmanagedSourceDirectories := Seq(baseDirectory.value / "compiler" / "src" / "main" / "scala"),
    Compile / unmanagedResourceDirectories := Seq(baseDirectory.value / "compiler" / "src" / "main" / "resources"),
    Test / unmanagedSourceDirectories := Seq(baseDirectory.value / "compiler" / "src" / "test" / "scala"),
    libraryDependencies += "org.scalameta" %% "munit" % "1.2.4" % Test,
    testFrameworks += new TestFramework("munit.Framework"),
    scalacOptions ++= Seq("-deprecation", "-feature"),
    Compile / run / mainClass := Some("veriqen.Main")
  )
