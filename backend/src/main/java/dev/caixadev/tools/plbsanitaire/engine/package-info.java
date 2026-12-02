/**
 * Moteur de calcul des canalisations d'eau froide et d'eau chaude sanitaire
 * de l'outil {@code plb-sanitaire} (ADR-0013).
 *
 * <p>Regles du package (identiques a {@code cvc-gaines}, ADR-0010) :
 * <ul>
 *   <li><b>Java pur</b> : aucune dependance hors {@code java.*}, ni vers le
 *       moteur {@code cvc-gaines}. Verifie par {@code EnginePurityTest}.</li>
 *   <li><b>Unites SI</b> partout : m, m3/s, Pa, kg/m3, Pa.s, m2/s, degres
 *       Celsius pour les temperatures saisies. Les conversions (l/s, mm, bar)
 *       se font a la frontiere ({@link Units}).</li>
 *   <li><b>Objets immuables</b> ({@code record}) ; une entree invalide leve
 *       {@link IllegalArgumentException} avec un message explicite.</li>
 *   <li><b>Valeurs sourcees</b> : chaque coefficient ou table cite sa
 *       reference. Les valeurs marquees {@code A RELIRE} doivent etre
 *       verifiees par le porteur contre la norme avant usage en production
 *       (ADR-0013, points a relire).</li>
 * </ul>
 */
package dev.caixadev.tools.plbsanitaire.engine;
