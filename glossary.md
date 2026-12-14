# Glossary: Macedonian electricians' vocabulary

Goes into the extraction prompt and, shortened, into Whisper's prompt hint.
**Status: starter list, not yet checked against real messages.** Fill and correct it from the first voice messages, and mark each line ✔ once heard in a real one.

## Materials → normalised item / unit
| Said | Normalised `item` | `unit` | Notes |
|---|---|---|---|
| кабел, жица, ППЈ / ПП-Ј 3 по 2,5 / 3 по 1,5 | кабел ППЈ 3x2,5 / 3x1,5 | m | "три по два и пол" = 3x2,5 |
| ролна (кабел) | кабел … | ролна | Keep as ролна; don't convert to metres without asking |
| штекер, приклучница, шуко | штекер | ком | |
| прекинувач, клуч | прекинувач | ком | |
| разводна кутија, дозна | разводна кутија | ком | |
| табла, разводна табла | разводна табла | ком | |
| осигурувач, автомат, автоматски осигурувач (16 ампери) | автоматски осигурувач 16A | ком | |
| FID, ФИД, диференцијална склопка | FID склопка | ком | |
| сијалица, светилка, LED панел | as said | ком | |
| црево, гофрирано црево | гофрирано црево | m | |
| канал, PVC канал | PVC канал | m | |

## Hours and quantities as spoken
| Said | Value |
|---|---|
| пола час, половина час | 0.5 |
| час и пол | 1.5 |
| од 8 до 4 | 8 (no break deducted unless he says so) |
| цел ден | null + missing_fields (ask) |
| еден-два, два-три | null + missing_fields (ask) |
| дваесетина, десетина | 20 / 10, and list in missing_fields |
| педесетина метри | 50, and list in missing_fields |

## Words to watch in transcription
мајстор, работа, часови, материјал, комбе, кај (+ customer name), денеска, вчера, утре.

## Whisper prompt hint (draft, keep under ~200 tokens)
> Мајстор електричар, дневен извештај. Кабел ППЈ три по два и пол, штекери, прекинувачи, разводна кутија, табла, автоматски осигурувач, FID склопка, гофрирано црево. Кај Петровски, час и пол.
