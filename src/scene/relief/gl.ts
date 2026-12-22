/**
 * Один WebGL на все плашки, листы и песок: браузер даёт не больше десятка контекстов на страницу, а предметов много.
 * Рисуем в общий скрытый холст и переносим кадр в холст самого предмета.
 */
type Uniform = number | readonly number[] | WebGLTexture

const VERTEX = `#version 300 es
in vec2 at;
void main() { gl_Position = vec4(at, 0.0, 1.0); }`

const fragment = (body: string) => `#version 300 es
precision highp float;
precision highp int;
uniform vec4 frame_; // начало кадра в точках предмета и размер кадра
uniform float dots_; // точек экрана в точке предмета
out vec4 color_;
${body}
void main() { color_ = paint_(vec2(gl_FragCoord.x, frame_.w - gl_FragCoord.y) / dots_ + frame_.xy); }`

interface Program { it: WebGLProgram; at: Map<string, WebGLUniformLocation | null> }

export class Shade {
  readonly canvas = document.createElement('canvas')
  readonly gl: WebGL2RenderingContext
  private programs = new Map<string, Program | null>()
  lost = false

  private constructor(gl: WebGL2RenderingContext) {
    this.gl = gl
    this.canvas = gl.canvas as HTMLCanvasElement
    this.canvas.addEventListener('webglcontextlost', () => { this.lost = true })
    const square = gl.createBuffer()
    gl.bindBuffer(gl.ARRAY_BUFFER, square)
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW)
    gl.enableVertexAttribArray(0)
    gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0)
  }

  private static one: Shade | null | undefined
  /** null — у браузера нет WebGL 2: тогда всё остаётся прежним рисунком. */
  static get(): Shade | null {
    if (Shade.one === undefined || Shade.one?.lost) {
      const gl = document.createElement('canvas').getContext('webgl2', { alpha: true, premultipliedAlpha: true, antialias: false, depth: false, preserveDrawingBuffer: true })
      Shade.one = gl ? new Shade(gl) : null
    }
    return Shade.one
  }

  private program(source: string): Program | null {
    const known = this.programs.get(source)
    if (known !== undefined) return known
    const gl = this.gl
    const it = gl.createProgram()
    for (const [kind, text] of [[gl.VERTEX_SHADER, VERTEX], [gl.FRAGMENT_SHADER, fragment(source)]] as const) {
      const shader = gl.createShader(kind)!
      gl.shaderSource(shader, text)
      gl.compileShader(shader)
      if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) console.warn('рельеф: шейдер не собрался', gl.getShaderInfoLog(shader))
      gl.attachShader(it, shader)
    }
    gl.bindAttribLocation(it, 0, 'at')
    gl.linkProgram(it)
    const made = gl.getProgramParameter(it, gl.LINK_STATUS) ? { it, at: new Map<string, WebGLUniformLocation | null>() } : null
    this.programs.set(source, made)
    return made
  }

  texture(from: TexImageSource | null, smooth = true) {
    const gl = this.gl
    const t = gl.createTexture()
    gl.bindTexture(gl.TEXTURE_2D, t)
    const filter = smooth ? gl.LINEAR : gl.NEAREST
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, filter)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, filter)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE)
    if (from) {
      gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true)
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, from)
      gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false)
    }
    return t
  }

  data(t: WebGLTexture, w: number, h: number, bytes: Uint8Array) {
    const gl = this.gl
    gl.bindTexture(gl.TEXTURE_2D, t)
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, w, h, 0, gl.RGBA, gl.UNSIGNED_BYTE, bytes)
  }

  /** Рисует [source] в [to]: [x], [y] — левый верхний угол кадра в точках предмета, [dots] — плотность экрана. */
  draw(source: string, to: HTMLCanvasElement, x: number, y: number, dots: number, set: Record<string, Uniform>): boolean {
    const program = this.program(source)
    const w = to.width
    const h = to.height
    if (!program || !w || !h || this.lost) return false
    const gl = this.gl
    if (this.canvas.width < w || this.canvas.height < h) {
      this.canvas.width = Math.max(this.canvas.width, w)
      this.canvas.height = Math.max(this.canvas.height, h)
    }
    gl.viewport(0, 0, w, h)
    gl.useProgram(program.it)
    let unit = 0
    const all: Record<string, Uniform> = { ...set, frame_: [x, y, w, h], dots_: dots }
    for (const name in all) {
      if (!program.at.has(name)) program.at.set(name, gl.getUniformLocation(program.it, name))
      const at = program.at.get(name)!
      if (!at) continue
      const v = all[name]
      if (typeof v === 'number') gl.uniform1f(at, v)
      else if (Array.isArray(v)) {
        if (v.length === 2) gl.uniform2fv(at, v)
        else if (v.length === 3) gl.uniform3fv(at, v)
        else gl.uniform4fv(at, v)
      } else {
        gl.activeTexture(gl.TEXTURE0 + unit)
        gl.bindTexture(gl.TEXTURE_2D, v as WebGLTexture)
        gl.uniform1i(at, unit++)
      }
    }
    gl.activeTexture(gl.TEXTURE0)
    gl.drawArrays(gl.TRIANGLES, 0, 3)
    const ctx = to.getContext('2d')
    if (!ctx) return false
    ctx.clearRect(0, 0, w, h)
    // Наш кадр лежит в левом нижнем углу общего холста.
    ctx.drawImage(this.canvas, 0, this.canvas.height - h, w, h, 0, 0, w, h)
    return true
  }
}
