/// <reference path="../pb_data/types.d.ts" />

// Cuenta cuántas veces se copió una rutina publicada (para ordenar "las más copiadas").
// Nadie puede escribir `copies` directamente (reglas de la colección); solo este endpoint lo sube,
// una vez por llamada y sin contar las copias que el autor hace de su propia rutina.
routerAdd("POST", "/api/gym/routines/{id}/copy", (e) => {
    const auth = e.auth
    if (!auth) throw new UnauthorizedError("Inicia sesión.")
    const id = e.request.pathValue("id")
    let routine
    try {
        routine = $app.findRecordById("routines", id)
    } catch (_) {
        throw new NotFoundError("La rutina ya no existe.")
    }
    if (routine.getString("author") !== auth.id) {
        $app.db().newQuery("UPDATE routines SET copies = copies + 1 WHERE id = {:id}").bind({ id: id }).execute()
    }
    return e.json(200, { ok: true })
})
