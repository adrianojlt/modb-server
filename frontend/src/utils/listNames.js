const MAX_NAME_LENGTH = 40

/** The name as the server stores it: without the spaces around it and without line breaks. */
export function cleanListName(text) {
  return text.replace(/[\p{Cc}\p{Zl}\p{Zp}]/gu, ' ').trim()
}

/** Whether the name is taken is up to the server, which knows the lists changed in the app. */
export function getListNameError(name) {
  if (!name) {
    return 'Escreve um nome'
  }
  return name.length > MAX_NAME_LENGTH
    ? `O nome pode ter no máximo ${MAX_NAME_LENGTH} caracteres`
    : ''
}

/** The text to compare names by: without case, accents or the spaces around it. */
function foldText(text) {
  return text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim()
}

/** Whether the text of the filter is a part of the name. An empty one is a part of all of them. */
export function matchesListFilter(name, filterText) {
  return foldText(name).includes(foldText(filterText))
}
