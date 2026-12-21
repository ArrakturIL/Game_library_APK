/** Снимок 3D-комнаты для сцены с кейсом: её стена за спиной камеры. Нет 3D — нет и снимка. */
let take: (() => HTMLCanvasElement | undefined) | undefined
export const setRoomSnapshot = (f: typeof take) => void (take = f)
export const roomSnapshot = () => take?.()
