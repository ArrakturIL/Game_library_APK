extends Node2D

const ROOM = preload("res://art/demo_room.webp")
const CASE = preload("res://art/demo_case.webp")
const HANDLE = preload("res://art/demo_handle.webp")
const LATCH = preload("res://art/latch.wav")
const GOLD = Color("#ffdb97")
const DARK = Color("#23170f")

var progress := 0.0
var goal := 0.0
var speed := 0.0
var moving := false
var touch := -1
var origin := Vector2.ZERO
var initial := 0.0
var last_x := 0.0
var last_time := 0
var finger_speed := 0.0
var muted := false
var light: PointLight2D
var art: Sprite2D
var title: Label
var caption: Label
var toggle: Button
var sound: Button
var audio: AudioStreamPlayer
var art_material: CanvasTexture
var stable_motion := false

func _ready() -> void:
    var bridge = Engine.get_singleton("PrototypeFeedback") if Engine.has_singleton("PrototypeFeedback") else null
    stable_motion = bridge != null and bridge.reducedMotion()
    var gradient := Gradient.new()
    gradient.colors = PackedColorArray([Color(1.0, 0.82, 0.60, 0.8), Color(1.0, 0.82, 0.60, 0.0)])
    var lamp_texture := GradientTexture2D.new()
    lamp_texture.gradient = gradient
    lamp_texture.fill = GradientTexture2D.FILL_RADIAL
    lamp_texture.fill_from = Vector2(0.5, 0.5)
    lamp_texture.fill_to = Vector2(1.0, 0.5)
    lamp_texture.width = 256
    lamp_texture.height = 256
    light = PointLight2D.new()
    light.texture = lamp_texture
    light.energy = 0.32
    light.range_item_cull_mask = 2
    add_child(light)
    art_material = CanvasTexture.new()
    art_material.diffuse_texture = CASE
    art = Sprite2D.new()
    art.texture = art_material
    art.light_mask = 2
    add_child(art)
    title = Label.new()
    title.text = "Настолки"
    title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
    title.add_theme_color_override("font_color", GOLD)
    title.add_theme_font_size_override("font_size", 30)
    add_child(title)
    caption = Label.new()
    caption.text = "Godot · проба футляра"
    caption.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
    caption.add_theme_color_override("font_color", GOLD)
    add_child(caption)
    toggle = make_button("Открыть")
    toggle.pressed.connect(func(): settle(0.0 if progress >= 0.5 else 1.0))
    sound = make_button("Звук вкл.")
    sound.pressed.connect(func():
        muted = not muted
        sound.text = "Звук выкл." if muted else "Звук вкл."
    )
    audio = AudioStreamPlayer.new()
    audio.stream = LATCH
    audio.volume_db = -5.5
    add_child(audio)
    get_viewport().size_changed.connect(refresh)
    refresh()

func make_button(label: String) -> Button:
    var button := Button.new()
    button.text = label
    button.flat = true
    button.add_theme_color_override("font_color", GOLD)
    button.add_theme_color_override("font_hover_color", GOLD)
    add_child(button)
    return button

func settle(target: float, initial_speed: float = 0.0) -> void:
    if absf(progress - target) < 0.001:
        if goal != target:
            goal = target
            finish_motion()
        return
    goal = target
    speed = clampf(initial_speed, -8.0, 8.0)
    moving = not stable_motion
    if stable_motion:
        finish_motion()

func finish_motion() -> void:
    progress = goal
    moving = false
    refresh()
    if not muted:
        audio.play()
    var bridge = Engine.get_singleton("PrototypeFeedback") if Engine.has_singleton("PrototypeFeedback") else null
    if bridge != null:
        bridge.latch()

func _process(delta: float) -> void:
    if not moving:
        return
    var remaining := minf(delta, 0.075)
    while remaining > 0.0:
        var dt := minf(remaining, 1.0 / 120.0)
        speed += ((goal - progress) * 260.0 - speed * 25.15) * dt
        progress += speed * dt
        remaining -= dt
    if absf(progress - goal) < 0.001 and absf(speed) < 0.03:
        finish_motion()
    else:
        refresh()

func _unhandled_input(event: InputEvent) -> void:
    var dims := get_viewport_rect().size
    var travel := dims.x * 0.845
    if event is InputEventScreenTouch:
        if event.pressed and touch == -1:
            var x: float = event.position.x / dims.x
            var y: float = event.position.y / dims.y
            if y < 0.22 or y > 0.82 or (progress < 0.1 and x < 0.84):
                return
            touch = event.index
            moving = false
            origin = event.position
            initial = clampf(progress, 0.0, 1.0)
            last_x = origin.x
            last_time = Time.get_ticks_msec()
            finger_speed = 0.0
        elif not event.pressed and event.index == touch:
            touch = -1
            var dx: float = event.position.x - origin.x
            var projected := progress
            var vx := finger_speed if Time.get_ticks_msec() - last_time < 90 else 0.0
            if event.canceled:
                projected = initial
                vx = 0.0
            elif absf(dx) < 8.0:
                projected = 0.0 if initial >= 0.5 else 1.0
            else:
                projected -= vx / travel * 0.12
            settle(1.0 if projected >= 0.5 else 0.0, -vx / travel)
    elif event is InputEventScreenDrag and event.index == touch:
        var now := Time.get_ticks_msec()
        finger_speed = (event.position.x - last_x) * 1000.0 / maxf(1.0, now - last_time)
        last_time = now
        last_x = event.position.x
        progress = clampf(initial - (last_x - origin.x) / travel, 0.0, 1.0)
        refresh()

func refresh() -> void:
    var d := get_viewport_rect().size
    var p := clampf(progress, 0.0, 1.0)
    var case_width := d.x * 0.78
    var case_height := minf(case_width * 1.30, d.y * 0.75)
    var f := minf(case_width / CASE.get_width(), case_height / CASE.get_height())
    art.scale = Vector2(f, f)
    art.position = Vector2(d.x * 0.845 * (1.0 - p) + case_width * 0.64, d.y * 0.5)
    art.modulate.a = clampf(p / 0.22, 0.0, 1.0)
    light.position = Vector2(d.x * (0.85 - 0.39 * p), d.y * 0.48)
    light.texture_scale = d.x * 1.44 / 256.0
    title.position = Vector2(0, 42)
    title.size.x = d.x
    caption.position = Vector2(0, d.y - 100)
    caption.size.x = d.x
    toggle.position = Vector2(d.x * 0.5 - 92, d.y - 75)
    sound.position = Vector2(d.x * 0.5 + 8, d.y - 75)
    toggle.text = "Закрыть" if p >= 0.5 else "Открыть"
    queue_redraw()

func _draw() -> void:
    var d := get_viewport_rect().size
    var scale_factor := maxf(d.x / ROOM.get_width(), d.y / ROOM.get_height())
    var img_size := ROOM.get_size() * scale_factor
    draw_texture_rect(ROOM, Rect2((d - img_size) * 0.5, img_size), false)
    var p := clampf(progress, 0.0, 1.0)
    draw_rect(Rect2(Vector2.ZERO, d), Color(0.0, 0.0, 0.0, 0.32 * p))
    var handle_height := d.x * 0.78 * 1.3 * 0.66
    var handle_width := minf(d.x * 0.138, handle_height * HANDLE.get_width() / HANDLE.get_height())
    draw_texture_rect(HANDLE, Rect2(Vector2(d.x - handle_width - (d.x * 0.845 * p * 0.11),
        (d.y - handle_height) * 0.5), Vector2(handle_width, handle_height)), false,
        Color(1.0, 1.0, 1.0, clampf(1.0 - p * 1.65, 0.0, 1.0)))
