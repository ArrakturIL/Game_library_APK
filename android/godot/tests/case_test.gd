extends SceneTree

func _initialize() -> void:
    call_deferred("_run")

func _run() -> void:
    var demo = load("res://case.tscn").instantiate()
    root.add_child(demo)
    demo.muted = true
    var dims: Vector2 = root.get_visible_rect().size
    var start := Vector2(dims.x * 0.95, dims.y * 0.5)
    var down := InputEventScreenTouch.new()
    down.pressed = true
    down.position = start
    demo._unhandled_input(down)
    var move := InputEventScreenDrag.new()
    move.position = start - Vector2(dims.x * 0.845 * 0.40, 0)
    demo._unhandled_input(move)
    if absf(demo.progress - 0.40) > 0.001:
        quit(1)
        return
    demo.last_time -= 100
    var up := InputEventScreenTouch.new()
    up.position = move.position
    demo._unhandled_input(up)
    if demo.goal != 0.0:
        quit(2)
        return
    for i in 120:
        demo._process(1.0 / 120.0)
    demo._unhandled_input(down)
    move.position = start - Vector2(dims.x * 0.845 * 0.75, 0)
    demo._unhandled_input(move)
    demo.last_time -= 100
    up.position = move.position
    demo._unhandled_input(up)
    if demo.goal != 1.0:
        quit(3)
        return
    for i in 120:
        demo._process(1.0 / 120.0)
    if demo.moving or absf(demo.progress - 1.0) > 0.001:
        quit(4)
        return
    root.remove_child(demo)
    demo.free()
    print("PASS: drag follows finger, slow short release closes, long release opens and settles")
    quit(0)
