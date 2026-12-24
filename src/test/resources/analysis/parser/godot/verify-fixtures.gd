extends SceneTree

func _init() -> void:
    var expected := {"single-row.tres": 1, "two-rows.tres": 2, "special-values.tres": 1}
    for filename in expected:
        var root = load("res://" + filename)
        if root == null:
            printerr("FIXTURE_FAILED " + filename)
            quit(1)
            return
        var rows = root.get("Rows")
        if rows.size() != expected[filename] or rows[0].get("Id") != 1:
            printerr("FIXTURE_FAILED " + filename + " values")
            quit(1)
            return
        if filename == "two-rows.tres" and rows[1].get("Id") != 2:
            printerr("FIXTURE_FAILED second row")
            quit(1)
            return
        if filename == "special-values.tres" and rows[0].get("Notes") != "Note = \"quote\" [tag]\nNext line":
            printerr("FIXTURE_FAILED string escaping")
            quit(1)
            return
        print("FIXTURE_OK " + filename + " rows=" + str(rows.size()))
    quit(0)
