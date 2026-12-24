# Publicar una versión

Actualizado: 2026-12-23

Procedimiento para sacar una versión con etiqueta y notas, **sin APK**. Decisión y alternativas:
[ADR-0011](adr/0011-version-publicacion-y-licencias.md). **Todavía no se ha ejecutado entero**: v0.1.0 será la primera.

**Reglas:**

- **Ningún agente publica una versión sin el sí expreso de Tomás a ese borrador**, ni aprueba el environment `release`.
- Entre el merge y la publicación **no se mergea nada más**: otro push a `main` cancela la firma pendiente y movería la referencia.
- Si algo no coincide, se para y se avisa a Tomás.

**Huella SHA-256 del certificado de firma** (es pública: va dentro de cada APK firmado):

```
a675082196a2c1b9144fda24db5efd5ce141084c942e1f444ea7c82b26521822
```

Leída el 2026-12-22 en el log del [run 51107114338](https://github.com/techtsantana/kia-connect-android/actions/runs/51107114338) y en su APK. Tomás la
contrasta una vez con su keystore antes de la primera publicación.

## Antes: el PR de la versión

- `versionName` y `versionCode` en `app/build.gradle.kts`, a la vez: `MAYOR × 10000 + MENOR × 100 + PARCHE`, con MENOR y PARCHE de 0 a 99. Lo comprueba `AppVersionTest`.
- Las notas en `docs/releases/v<versión>.md`, revisadas en el mismo PR. Llevan dos marcas, `{{COMMIT}}` y `{{SHA256_APK}}`, que no se conocen hasta el merge.

## Pasos

Las órdenes son de PowerShell, salvo la del certificado. Los bloques `& { … }` se pegan enteros: así, si algo falla, se para todo el bloque también en una
consola. Un error en rojo significa parar y mirar, no seguir con el paso siguiente.

```powershell
$repo = 'techtsantana/kia-connect-android'
$v    = '0.1.0'
$sha  = '<commit de merge, los 40 caracteres>'
$run  = '<id del run de APK release firmado sobre $sha>'
$dir  = '<carpeta vacía fuera del repo>'
$clon = '<ruta absoluta del repo>'
if ($sha -cnotmatch '^[0-9a-f]{40}$') { throw 'Hace falta el SHA completo' }
```

`$sha` va siempre completo: `gh release create --target` no acepta uno corto. `git -C $clon rev-parse origin/main`, después de un `git fetch`, lo da entero.

1. **Merge** del PR. El run de `APK Android` tiene que estar en verde **sobre `$sha`**: la comprobación de módulos y licencias solo está ahí.

2. **Tomás aprueba** el environment `release` en el run de `APK release firmado` de ese commit.

3. **Comprobar el APK firmado.** Es para la prueba en el móvil de Tomás; no se publica.

   ```powershell
   & {
     $ErrorActionPreference = 'Stop'
     if (Test-Path "$dir\app-release.apk") { throw 'La carpeta ya tiene un APK: usa una vacía' }
     gh run view $run -R $repo --json headSha,headBranch,event,status,conclusion
     if ($LASTEXITCODE -ne 0) { throw 'No se ha podido leer el run' }
     gh run download $run -R $repo -n kia-connect-release-apk -D $dir
     if ($LASTEXITCODE -ne 0) { throw 'No se ha podido descargar el APK' }
     (Get-FileHash "$dir\app-release.apk" -Algorithm SHA256 -ErrorAction Stop).Hash.ToLower()
   }
   ```

   Tiene que cumplirse todo:

   - `headSha` = `$sha`, `headBranch` = `main`, `event` = `push` y `conclusion` = `success`;
   - el SHA-256 = «SHA-256 del APK» del resumen del run;
   - la versión del resumen = la que se publica (`0.1.0 (100)`);
   - la huella del certificado escrita arriba, en el log (`certificate SHA-256 digest`) y en el fichero descargado:

   ```bash
   # Git Bash, en la carpeta del APK. La firma la valida apksigner en el run; esto solo mira el certificado del fichero.
   rsa=$(unzip -Z1 app-release.apk 'META-INF/*.RSA')
   unzip -p app-release.apk "$rsa" | openssl pkcs7 -inform DER -print_certs | openssl x509 -outform DER | sha256sum
   ```

4. **Tomás instala ese fichero encima** y hace la prueba de la versión (para 0.1.0, Q-T43, en [`desarrollo.md`](desarrollo.md#q-t43-combustible-según-el-motor-43)).
   Si algo falla, no se publica: se arregla en otro PR y se empieza de nuevo.

5. **Notas finales y borrador.** Las notas se leen **del commit `$sha`**, no de la carpeta de trabajo, y se guardan fuera del repo con los dos valores puestos.
   El borrador solo se crea si todo lo anterior ha ido bien. `OutputEncoding` hace que PowerShell 5.1 lea bien los acentos; las llaves de `${sha}` son
   necesarias, porque van seguidas de dos puntos:

   ```powershell
   & {
     $ErrorActionPreference = 'Stop'
     [Console]::OutputEncoding = New-Object Text.UTF8Encoding $false
     if ($sha -cnotmatch '^[0-9a-f]{40}$') { throw 'Hace falta el SHA completo' }
     $notas = "$dir\notas.md"
     $apk = (Get-FileHash "$dir\app-release.apk" -Algorithm SHA256 -ErrorAction Stop).Hash.ToLower()
     git -C $clon fetch origin main
     if ($LASTEXITCODE -ne 0) { throw 'No se ha podido actualizar el clon' }
     $lineas = git -C $clon show "${sha}:docs/releases/v$v.md"
     if ($LASTEXITCODE -ne 0) { throw 'No se han podido leer las notas de ese commit' }
     $texto = ($lineas -join "`n") + "`n"
     $texto = $texto.Replace('{{COMMIT}}', $sha).Replace('{{SHA256_APK}}', $apk)
     if ($texto.Contains('{{')) { throw 'Queda una marca sin sustituir' }
     [IO.File]::WriteAllText($notas, $texto)
     gh release create "v$v" --draft --target $sha --title "Lector KC $v" --notes-file $notas -R $repo
     if ($LASTEXITCODE -ne 0) { throw 'gh ha fallado: mira si el borrador existe antes de repetir' }
   }
   ```

6. **Comprobar el borrador:**

   ```powershell
   gh release view "v$v" -R $repo --json isDraft,targetCommitish,name,body,assets
   ```

   `isDraft` = `true`, `targetCommitish` = `$sha`, el título, el texto igual a `$dir\notas.md` (los finales de línea pueden variar) y **ningún fichero adjunto**.
   Si no coincide: borrar ese borrador (`gh release delete "v$v" --yes -R $repo`) y volver al paso 5. `--yes` quita la pregunta de confirmación: solo se
   usa con un borrador (`isDraft` = `true`) o con el OK de Tomás.

7. **Publicar:**

   1. Enseñar a Tomás el borrador completo: título, notas finales y que no lleva adjuntos. **Tomás confirma expresamente que se publica ese texto.** No vale
      como ese sí la aprobación del plan, del PR ni del environment.
   2. Justo antes, repetir el paso 6 y confirmar que nada ha cambiado. Si ha cambiado, se pregunta otra vez.
   3. `gh release edit "v$v" --draft=false -R $repo`
   4. **Si da error**, no repetirlo a ciegas: mirar `isDraft`. Con `false`, ya está publicada. Con `true`, volver al punto 2 y reintentar una vez. Si vuelve a
      fallar, o no se puede leer, parar y avisar.

8. **Comprobar la etiqueta**, que GitHub crea al publicar: `git -C $clon ls-remote --tags origin "v$v"` tiene que dar `$sha`. Si no, avisar a Tomás enseguida.

9. **Cerrar las issues** de la versión con el enlace. Tomás guarda su copia del APK: el artefacto caduca a los 30 días.

Crear una etiqueta no lanza ningún workflow.

## Marcha atrás

- **Release:** `gh release delete "v$v" --cleanup-tag --yes -R $repo`, solo con el OK de Tomás. No recupera lo que alguien ya haya descargado.
- **Código:** un PR con `git revert -m 1 <merge>` que **mantenga un `versionCode` mayor** que el instalado; con uno menor, Android no lo instala encima.
- **Móvil:** no se vuelve al APK anterior. Desinstalar borra la sesión y el perfil y pone a cero el contador de peticiones. Se arregla con una versión nueva.
