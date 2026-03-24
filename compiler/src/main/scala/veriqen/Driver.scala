package veriqen

import java.nio.file.{Files, Path}

final case class Compilation(
    path: Path,
    source: String,
    module: Module,
    checked: CheckedModule,
    allModules: List[Module],
    allChecked: List[CheckedModule],
    modulePaths: Map[String, Path]
)

object Driver:
  def compile(path: Path): Either[VeriqenError, Compilation] =
    val normalized = path.toAbsolutePath.normalize
    for
      loaded <- loadModuleGraph(normalized, Map.empty, Set.empty)
      checkedModules <- Checker.checkProgram(loaded.values.toList.map(_.module))
      rootLoaded <- loaded.get(normalized).toRight(
        VeriqenError("module.entry-not-loaded", ErrorCategory.Type, s"Entry module '$normalized' was not loaded", None)
      )
      rootChecked <- checkedModules.find(_.module.name == rootLoaded.module.name).toRight(
        VeriqenError(
          "module.entry-not-checked",
          ErrorCategory.Type,
          s"Entry module '${rootLoaded.module.name}' was not typechecked",
          None
        )
      )
    yield Compilation(
      normalized,
      rootLoaded.source,
      rootLoaded.module,
      rootChecked,
      loaded.values.toList.map(_.module).sortBy(_.name),
      checkedModules.sortBy(_.module.name),
      loaded.values.map(loadedModule => loadedModule.module.name -> loadedModule.path).toMap
    )

  private final case class LoadedModule(path: Path, source: String, module: Module)

  private def loadModuleGraph(
      path: Path,
      loaded: Map[Path, LoadedModule],
      stack: Set[Path]
  ): Either[VeriqenError, Map[Path, LoadedModule]] =
    if loaded.contains(path) then Right(loaded)
    else if !Files.exists(path) then
      Left(VeriqenError("module.import-not-found", ErrorCategory.Type, s"Imported module file '$path' was not found", None))
    else
      val source = Files.readString(path)
      val moduleName = moduleNameFor(path)
      Parser.parseModule(moduleName, source).flatMap { module =>
        loaded.values.find(_.module.name == module.name).filterNot(_.path == path) match
          case Some(existing) =>
            Left(
              VeriqenError(
                "module.duplicate-name",
                ErrorCategory.Type,
                s"Module name '${module.name}' is already provided by '${existing.path}'",
                None
              )
            )
          case None =>
            val updated = loaded + (path -> LoadedModule(path, source, module))
            module.uses.foldLeft[Either[VeriqenError, Map[Path, LoadedModule]]](Right(updated)) { (acc, useDecl) =>
              acc.flatMap { current =>
                val importPath = resolveImportPath(path, useDecl.moduleName)
                if stack.contains(importPath) then
                  Left(
                    VeriqenError(
                      "module.import-cycle",
                      ErrorCategory.Type,
                      s"Import cycle detected through module '${useDecl.moduleName}'",
                      Some(useDecl.span)
                    )
                  )
                else if !Files.exists(importPath) && !current.contains(importPath) then
                  Left(
                    VeriqenError(
                      "module.import-not-found",
                      ErrorCategory.Type,
                      s"Imported module '${useDecl.moduleName}' was not found at '$importPath'",
                      Some(useDecl.span)
                    )
                  )
                else
                  loadModuleGraph(importPath, current, stack + path)
              }
            }
      }

  private def moduleNameFor(path: Path): String =
    val fileName = path.getFileName.toString
    if fileName.endsWith(".veri") then fileName.dropRight(5) else fileName

  private def resolveImportPath(fromPath: Path, moduleName: String): Path =
    fromPath.toAbsolutePath.normalize.getParent.resolve(s"$moduleName.veri").normalize
