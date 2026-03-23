package veriqen

import java.nio.file.{Files, Path}

final case class Compilation(path: Path, source: String, module: Module, checked: CheckedModule)

object Driver:
  def compile(path: Path): Either[VeriqenError, Compilation] =
    val source = Files.readString(path)
    val moduleName = moduleNameFor(path)
    for
      module <- Parser.parseModule(moduleName, source)
      checked <- Checker.check(module)
    yield Compilation(path, source, module, checked)

  private def moduleNameFor(path: Path): String =
    val fileName = path.getFileName.toString
    if fileName.endsWith(".veri") then fileName.dropRight(5) else fileName
