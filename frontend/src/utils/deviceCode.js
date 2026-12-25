export const DEVICE_CODE_LENGTH = 6

export function cleanDeviceCode(raw) {
  if (typeof raw !== 'string') {
    return ''
  }

  return raw
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, '')
    .slice(0, DEVICE_CODE_LENGTH)
}

export function formatDeviceCode(raw) {
  const clean = cleanDeviceCode(raw)

  if (clean.length <= 3) {
    return clean
  }

  return `${clean.slice(0, 3)}-${clean.slice(3)}`
}

export function isCompleteDeviceCode(raw) {
  return cleanDeviceCode(raw).length === DEVICE_CODE_LENGTH
}
