extends Node3D

const GOLD := Color(1.0, 0.68, 0.12)
const BLUE := Color(0.10, 0.65, 1.0)
const DARK := Color(0.025, 0.045, 0.075)
var robot: Node3D
var status_label: Label
var phase := 0.0

func _ready() -> void:
    _make_world()
    _make_stage()
    _make_gosha()
    _make_ui()

func _process(delta: float) -> void:
    phase += delta
    if is_instance_valid(robot):
        robot.position.y = 1.48 + sin(phase * 1.5) * 0.055
        robot.rotation.y = sin(phase * 0.55) * 0.10

func _make_world() -> void:
    var world := WorldEnvironment.new()
    var env := Environment.new()
    env.background_mode = Environment.BG_SKY
    var sky := Sky.new()
    var sky_mat := ProceduralSkyMaterial.new()
    sky_mat.sky_top_color = Color(0.015, 0.045, 0.10)
    sky_mat.sky_horizon_color = Color(0.07, 0.13, 0.20)
    sky_mat.ground_bottom_color = Color(0.012, 0.018, 0.03)
    sky_mat.ground_horizon_color = Color(0.035, 0.055, 0.075)
    sky.sky_material = sky_mat
    env.sky = sky
    env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
    env.ambient_light_color = Color(0.28, 0.38, 0.55)
    env.ambient_light_energy = 0.7
    env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
    world.environment = env
    add_child(world)

    var camera := Camera3D.new()
    camera.position = Vector3(0, 3.2, 8.8)
    camera.look_at(Vector3(0, 1.2, 0), Vector3.UP)
    camera.fov = 48
    add_child(camera)

    var key := DirectionalLight3D.new()
    key.rotation_degrees = Vector3(-42, -28, 0)
    key.light_color = Color(0.70, 0.83, 1.0)
    key.light_energy = 1.25
    add_child(key)
    _add_point_light(Vector3(-2.2, 2.5, 0.2), BLUE, 2.0, 5.0)
    _add_point_light(Vector3(2.2, 2.0, -0.5), GOLD, 1.5, 4.0)

func _mat(color: Color, metallic := 0.0, roughness := 0.4, emission := Color.BLACK) -> StandardMaterial3D:
    var m := StandardMaterial3D.new()
    m.albedo_color = color
    m.metallic = metallic
    m.roughness = roughness
    if emission != Color.BLACK:
        m.emission_enabled = true
        m.emission = emission
        m.emission_energy_multiplier = 1.8
    return m

func _box(parent: Node3D, size: Vector3, pos: Vector3, material: Material, bevel := 0.08) -> MeshInstance3D:
    var mesh := BoxMesh.new()
    mesh.size = size
    var node := MeshInstance3D.new()
    node.mesh = mesh
    node.position = pos
    node.material_override = material
    parent.add_child(node)
    return node

func _sphere(parent: Node3D, radius: float, pos: Vector3, material: Material) -> MeshInstance3D:
    var mesh := SphereMesh.new()
    mesh.radius = radius
    mesh.height = radius * 2.0
    var node := MeshInstance3D.new()
    node.mesh = mesh
    node.position = pos
    node.material_override = material
    parent.add_child(node)
    return node

func _cylinder(parent: Node3D, radius: float, height: float, pos: Vector3, material: Material) -> MeshInstance3D:
    var mesh := CylinderMesh.new()
    mesh.top_radius = radius
    mesh.bottom_radius = radius
    mesh.height = height
    var node := MeshInstance3D.new()
    node.mesh = mesh
    node.position = pos
    node.material_override = material
    parent.add_child(node)
    return node

func _add_point_light(pos: Vector3, color: Color, energy: float, range_value: float) -> void:
    var light := OmniLight3D.new()
    light.position = pos
    light.light_color = color
    light.light_energy = energy
    light.omni_range = range_value
    add_child(light)

func _make_stage() -> void:
    var floor_mat := _mat(Color(0.035, 0.055, 0.085), 0.82, 0.24)
    _box(self, Vector3(9, 0.18, 7), Vector3(0, -0.18, 0), floor_mat)
    var ring_mat := _mat(Color(0.05, 0.25, 0.42), 0.65, 0.22, BLUE)
    for i in range(3):
        var ring := MeshInstance3D.new()
        var torus := TorusMesh.new()
        torus.inner_radius = 1.18 + i * 0.18
        torus.outer_radius = 1.21 + i * 0.18
        ring.mesh = torus
        ring.position = Vector3(0, 0.03 + i * 0.015, 0)
        ring.material_override = ring_mat
        add_child(ring)
    _box(self, Vector3(0.035, 0.02, 5.0), Vector3(-3.2, -0.07, 0), _mat(GOLD, 0.5, 0.25, GOLD))
    _box(self, Vector3(0.035, 0.02, 5.0), Vector3(3.2, -0.07, 0), _mat(BLUE, 0.5, 0.25, BLUE))

func _make_gosha() -> void:
    robot = Node3D.new()
    robot.position = Vector3(0, 1.48, 0)
    add_child(robot)
    var armor := _mat(Color(0.72, 0.82, 0.91), 0.72, 0.26)
    var dark := _mat(Color(0.025, 0.055, 0.09), 0.8, 0.2)
    var gold := _mat(GOLD, 0.65, 0.22, GOLD)
    var eye := _mat(Color(0.10, 0.78, 1.0), 0.25, 0.15, BLUE)
    _box(robot, Vector3(0.88, 0.92, 0.52), Vector3(0, -0.48, 0), armor)
    _box(robot, Vector3(0.64, 0.30, 0.55), Vector3(0, -0.98, 0), dark)
    _box(robot, Vector3(0.58, 0.12, 0.08), Vector3(0, -0.50, -0.30), gold)
    _box(robot, Vector3(0.44, 0.56, 0.42), Vector3(0, 0.38, 0), armor)
    _box(robot, Vector3(0.36, 0.30, 0.055), Vector3(0, 0.40, -0.225), dark)
    _sphere(robot, 0.055, Vector3(-0.105, 0.43, -0.275), eye)
    _sphere(robot, 0.055, Vector3(0.105, 0.43, -0.275), eye)
    _box(robot, Vector3(0.18, 0.025, 0.035), Vector3(0, 0.29, -0.27), eye)
    _cylinder(robot, 0.075, 0.14, Vector3(0, 0.69, 0), gold)
    _sphere(robot, 0.12, Vector3(-0.54, -0.40, 0), gold)
    _sphere(robot, 0.12, Vector3(0.54, -0.40, 0), gold)
    _box(robot, Vector3(0.20, 0.62, 0.22), Vector3(-0.57, -0.49, 0), armor)
    var right_arm := _box(robot, Vector3(0.20, 0.62, 0.22), Vector3(0.57, -0.49, 0), armor)
    right_arm.rotation.z = -0.45
    _sphere(robot, 0.16, Vector3(0.70, -0.08, 0), armor)
    _cylinder(robot, 0.11, 0.08, Vector3(0, -0.50, -0.34), gold)

func _make_ui() -> void:
    var layer := CanvasLayer.new()
    add_child(layer)
    var root := Control.new()
    root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
    layer.add_child(root)

    var title := Label.new()
    title.text = "⚡  М О Л Н И Я"
    title.add_theme_font_size_override("font_size",  thirty())
    title.add_theme_color_override("font_color", Color(1.0, 0.85, 0.48))
    title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
    title.anchor_left = 0.08
    title.anchor_right = 0.92
    title.offset_top = 34
    title.offset_bottom = 90
    root.add_child(title)

    var subtitle := Label.new()
    subtitle.text = "ЦЕНТР УПРАВЛЕНИЯ  •  3D"
    subtitle.add_theme_font_size_override("font_size", 15)
    subtitle.add_theme_color_override("font_color", Color(0.45, 0.78, 1.0))
    subtitle.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
    subtitle.anchor_left = 0.08
    subtitle.anchor_right = 0.92
    subtitle.offset_top = 94
    subtitle.offset_bottom = 122
    root.add_child(subtitle)

    var menu := GridContainer.new()
    menu.columns = 2
    menu.add_theme_constant_override("h_separation", 14)
    menu.add_theme_constant_override("v_separation", 12)
    menu.anchor_left = 0.07
    menu.anchor_right = 0.93
    menu.anchor_top = 0.70
    menu.anchor_bottom = 0.96
    root.add_child(menu)
    for item in ["ЗАДАЧИ", "ПОГОДА", "КАРТА", "СТАТИСТИКА", "АНТЕННЫ", "RF LAB"]:
        var button := Button.new()
        button.text = "⚡  " + item
        button.custom_minimum_size = Vector2(0, 66)
        button.size_flags_horizontal = Control.SIZE_EXPAND_FILL
        button.add_theme_font_size_override("font_size", 17)
        button.add_theme_color_override("font_color", Color(0.90, 0.95, 1.0))
        var style := StyleBoxFlat.new()
        style.bg_color = Color(0.035, 0.075, 0.12, 0.94)
        style.border_color = Color(0.95, 0.57, 0.12, 0.9)
        style.set_border_width_all(2)
        style.set_corner_radius_all(13)
        style.shadow_color = Color(0.0, 0.35, 0.8, 0.3)
        style.shadow_size = 8
        button.add_theme_stylebox_override("normal", style)
        button.add_theme_stylebox_override("hover", style)
        button.pressed.connect(_on_menu_pressed.bind(item))
        menu.add_child(button)

    status_label = Label.new()
    status_label.text = "ГОША • ПОМОЩНИК НА СВЯЗИ"
    status_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
    status_label.add_theme_font_size_override("font_size", 14)
    status_label.add_theme_color_override("font_color", Color(0.45, 0.82, 1.0))
    status_label.anchor_left = 0.05
    status_label.anchor_right = 0.95
    status_label.anchor_top = 0.62
    status_label.anchor_bottom = 0.67
    root.add_child(status_label)

func thirty() -> int:
    return  thirty_value()

func thirty_value() -> int:
    return 32

func _on_menu_pressed(item: String) -> void:
    status_label.text = "ГОША: ОТКРЫВАЮ " + item
