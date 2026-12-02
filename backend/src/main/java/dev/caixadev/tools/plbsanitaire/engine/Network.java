package dev.caixadev.tools.plbsanitaire.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reseau arborescent de distribution d'eau (EF ou ECS sans bouclage).
 *
 * <ul>
 *   <li>Un seul troncon racine (sans parent) : celui raccorde a l'origine
 *       (compteur, sortie de surpresseur, production d'ECS...).</li>
 *   <li>Les appareils sont portes par les troncons qui les desservent (au
 *       moins un appareil sur chaque terminal). Le debit de chaque troncon est
 *       le debit probable de tous les appareils situes en aval
 *       ({@link Simultaneity}), et non la somme des debits avals.</li>
 *   <li>Le denivele d'un troncon est l'altitude de sa fin moins celle de son
 *       debut (positif en montee) ; il consomme {@code rho g dz}.</li>
 *   <li>La pression a fournir a l'origine pour un point est la somme, de la
 *       racine a ce point, des pertes de charge et des pressions
 *       hydrostatiques. Le terminal le plus defavorise est celui qui en
 *       demande le plus. Si la pression disponible a l'origine est donnee, la
 *       pression residuelle de chaque point en est deduite ; la comparaison a
 *       une pression minimale de puisage reste a l'ingenieur (ADR-0013).</li>
 * </ul>
 */
public final class Network {

    /**
     * @param id                         identifiant unique du troncon
     * @param parentId                   troncon amont, {@code null} pour la racine
     * @param lengthM                    longueur, m
     * @param elevationChangeM           altitude fin - altitude debut, m
     * @param pipe                       tube ; {@code null} s'il doit etre dimensionne
     * @param roughnessM                 rugosite, m
     * @param fittings                   raccords et organes du troncon
     * @param singularAllowanceFraction  majoration forfaitaire (fraction de la perte lineique)
     * @param appliances                 appareils desservis en bout de troncon (obligatoires sur un terminal)
     */
    public record Node(String id, String parentId, double lengthM, double elevationChangeM, PipeSize pipe,
                       double roughnessM, List<Fitting> fittings, double singularAllowanceFraction,
                       List<ApplianceGroup> appliances) {
        public Node {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("identifiant de troncon obligatoire");
            }
            Units.requireNonNegative(lengthM, "longueur du troncon " + id);
            Units.requireFinite(elevationChangeM, "denivele du troncon " + id);
            Units.requireNonNegative(roughnessM, "rugosite du troncon " + id);
            Units.requireNonNegative(singularAllowanceFraction, "majoration forfaitaire du troncon " + id);
            fittings = fittings == null ? List.of() : List.copyOf(fittings);
            appliances = appliances == null ? List.of() : List.copyOf(appliances);
        }
    }

    /**
     * @param flow                    debit probable du troncon (appareils en aval)
     * @param pipe                    tube calcule ou impose
     * @param sizing                  dimensionnement, {@code null} si le tube etait impose
     * @param section                 calcul hydraulique du troncon
     * @param hydrostaticPressurePa   {@code rho g dz} du troncon, Pa
     * @param requiredOriginPressurePa pression a fournir a l'origine pour une pression nulle en bout, Pa
     * @param residualPressurePa      pression residuelle en bout, Pa ({@code null} sans pression d'origine)
     */
    public record NodeResult(String id, String parentId, Simultaneity.Result flow, PipeSize pipe,
                             Sizing.Result sizing, SectionResult section, double hydrostaticPressurePa,
                             double requiredOriginPressurePa, Double residualPressurePa) {
    }

    /**
     * @param terminalId               terminal en bout de chemin
     * @param path                     troncons de la racine au terminal
     * @param pressureDropPa           pertes de charge cumulees, Pa
     * @param hydrostaticPressurePa    pression hydrostatique cumulee, Pa
     * @param requiredOriginPressurePa pression a fournir a l'origine, Pa
     * @param residualPressurePa       pression residuelle, Pa ({@code null} sans pression d'origine)
     */
    public record TerminalResult(String terminalId, List<String> path, double pressureDropPa,
                                 double hydrostaticPressurePa, double requiredOriginPressurePa,
                                 Double residualPressurePa) {
    }

    public record Result(Simultaneity.Result totalFlow, String criticalTerminalId,
                         double criticalRequiredOriginPressurePa, Double criticalResidualPressurePa,
                         List<NodeResult> sections, List<TerminalResult> terminals) {
    }

    /**
     * @param nodes                troncons
     * @param water                eau transportee
     * @param simultaneity         regle du coefficient de simultaneite, ou {@code null} (formule du DTU)
     * @param sizing               criteres, obligatoires si un troncon n'a pas de tube
     * @param series               serie de tubes pour le dimensionnement
     * @param originPressurePa     pression disponible a l'origine, Pa, ou {@code null}
     */
    public record Input(List<Node> nodes, Water water, Simultaneity.Rule simultaneity, Sizing.Criteria sizing,
                        List<PipeSize> series, Double originPressurePa) {
    }

    private Network() {
    }

    public static Result calculate(Input input) {
        List<Node> nodes = input.nodes();
        if (nodes == null || nodes.isEmpty()) {
            throw new IllegalArgumentException("le reseau doit comporter au moins un troncon");
        }
        if (input.water() == null) {
            throw new IllegalArgumentException("eau transportee obligatoire");
        }
        if (input.originPressurePa() != null) {
            Units.requireNonNegative(input.originPressurePa(), "pression disponible a l'origine");
        }
        Map<String, Node> byId = new LinkedHashMap<>();
        for (Node n : nodes) {
            if (byId.put(n.id(), n) != null) {
                throw new IllegalArgumentException("identifiant de troncon en double : " + n.id());
            }
        }
        Map<String, List<String>> children = new HashMap<>();
        String root = null;
        for (Node n : nodes) {
            if (n.parentId() == null) {
                if (root != null) {
                    throw new IllegalArgumentException("plusieurs troncons racines : " + root + ", " + n.id());
                }
                root = n.id();
            } else {
                if (!byId.containsKey(n.parentId())) {
                    throw new IllegalArgumentException("troncon " + n.id() + " : parent inconnu " + n.parentId());
                }
                children.computeIfAbsent(n.parentId(), k -> new ArrayList<>()).add(n.id());
            }
        }
        if (root == null) {
            throw new IllegalArgumentException("aucun troncon racine (troncon sans parent)");
        }

        // Ordre racine -> feuilles ; un troncon non atteint appartient a un cycle.
        List<String> order = new ArrayList<>();
        Deque<String> queue = new ArrayDeque<>(List.of(root));
        Set<String> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            String id = queue.removeFirst();
            seen.add(id);
            order.add(id);
            queue.addAll(children.getOrDefault(id, List.of()));
        }
        if (seen.size() != byId.size()) {
            List<String> orphan = byId.keySet().stream().filter(id -> !seen.contains(id)).toList();
            throw new IllegalArgumentException("troncons non relies a la racine (cycle) : " + orphan);
        }

        // Appareils en aval : feuilles d'abord.
        Map<String, Integer> count = new HashMap<>();
        Map<String, Double> baseSum = new HashMap<>();
        for (int i = order.size() - 1; i >= 0; i--) {
            Node n = byId.get(order.get(i));
            List<String> kids = children.getOrDefault(n.id(), List.of());
            if (kids.isEmpty() && n.appliances().isEmpty()) {
                throw new IllegalArgumentException("terminal " + n.id() + " : au moins un appareil desservi");
            }
            int x = n.appliances().stream().mapToInt(ApplianceGroup::count).sum();
            double q = n.appliances().stream().mapToDouble(ApplianceGroup::totalBaseFlowM3s).sum();
            for (String k : kids) {
                x += count.get(k);
                q += baseSum.get(k);
            }
            count.put(n.id(), x);
            baseSum.put(n.id(), q);
        }

        Map<String, NodeResult> results = new LinkedHashMap<>();
        for (String id : order) {
            Node n = byId.get(id);
            Simultaneity.Result flow = Simultaneity.of(count.get(id), baseSum.get(id), input.simultaneity());
            PipeSize pipe = n.pipe();
            Sizing.Result sized = null;
            if (pipe == null) {
                if (input.sizing() == null) {
                    throw new IllegalArgumentException("troncon " + id
                            + " : tube absent ; fournir un tube ou des criteres de dimensionnement");
                }
                try {
                    sized = Sizing.size(flow.probableFlowM3s(), input.series(), n.roughnessM(), input.sizing(),
                            input.water());
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("troncon " + id + " : " + e.getMessage(), e);
                }
                pipe = sized.pipe();
            }
            SectionResult section = new Section(flow.probableFlowM3s(), n.lengthM(), pipe, n.roughnessM(),
                    n.fittings(), n.singularAllowanceFraction()).calculate(input.water());
            double hydrostatic = input.water().hydrostaticPressure(n.elevationChangeM());
            double upstream = n.parentId() == null ? 0 : results.get(n.parentId()).requiredOriginPressurePa();
            double required = upstream + section.totalPressureDropPa() + hydrostatic;
            Double residual = input.originPressurePa() == null ? null : input.originPressurePa() - required;
            results.put(id, new NodeResult(id, n.parentId(), flow, pipe, sized, section, hydrostatic, required,
                    residual));
        }

        List<TerminalResult> terminals = new ArrayList<>();
        for (String id : order) {
            if (!children.getOrDefault(id, List.of()).isEmpty()) {
                continue;
            }
            List<String> path = new ArrayList<>();
            double drop = 0;
            double hydro = 0;
            for (String cur = id; cur != null; cur = byId.get(cur).parentId()) {
                NodeResult r = results.get(cur);
                path.add(0, cur);
                drop += r.section().totalPressureDropPa();
                hydro += r.hydrostaticPressurePa();
            }
            NodeResult end = results.get(id);
            terminals.add(new TerminalResult(id, List.copyOf(path), drop, hydro, end.requiredOriginPressurePa(),
                    end.residualPressurePa()));
        }
        TerminalResult critical = terminals.stream()
                .max((a, b) -> Double.compare(a.requiredOriginPressurePa(), b.requiredOriginPressurePa()))
                .orElseThrow();

        return new Result(results.get(root).flow(), critical.terminalId(), critical.requiredOriginPressurePa(),
                critical.residualPressurePa(), List.copyOf(results.values()), List.copyOf(terminals));
    }
}
