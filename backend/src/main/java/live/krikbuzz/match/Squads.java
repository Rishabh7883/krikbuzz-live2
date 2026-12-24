package live.krikbuzz.match;

import java.util.List;
import java.util.Map;

/** Invented teams and players, in batting order. Skill numbers only steer the simulator. */
public final class Squads {
    /** @param batting 0 to 1, how well they bat. @param bowls whether they bowl. */
    public record Player(String name, double batting, boolean bowls) {}

    public record Team(String code, String name, List<Player> players) {
        public Player player(String name) {
            return players.stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow();
        }

        public Player keeper() {
            return players.get(4);
        }
    }

    private static final Map<String, Team> TEAMS = Map.of(
            "MUM", team("MUM", "Mumbai Monsoon",
                    "Advait Karnik", "Zubin Daruwala", "Rohan Sabnis", "Imran Tamboli", "Kedar Phatak",
                    "Neil Fonseca", "Omkar Gawde", "Tejas Mhatre", "Farhan Lokhandwala", "Yash Bhoir", "Jaideep Solkar"),
            "CHE", team("CHE", "Chennai Cyclones",
                    "Aravind Selvan", "Pranav Rajagopal", "Karthikeyan Mudaliar", "Joel Devasagayam", "Naveen Thangaraj",
                    "Sathya Murugan", "Dinesh Arumugam", "Vetri Pandian", "Harish Kumaraguru", "Irfan Maricar", "Bala Ezhilan"),
            "KOL", team("KOL", "Kolkata Kites",
                    "Anirban Lahiri", "Sourish Bagchi", "Tathagata Nandy", "Rehan Mollah", "Debjit Kundu",
                    "Arko Sanyal", "Pritam Haldar", "Subho Maity", "Nilanjan Dhar", "Wasim Laskar", "Rick Gomes"),
            "JAI", team("JAI", "Jaipur Jackals",
                    "Devraj Shekhawat", "Kunal Mahnot", "Bhanu Rathore", "Sameer Qureshi", "Lokesh Meghwal",
                    "Vikram Khangarot", "Gaurav Bairwa", "Aslam Mirasi", "Hemant Poonia", "Mukul Tak", "Ranveer Jhala"));

    private Squads() {}

    public static Team team(String code) {
        return TEAMS.get(code);
    }

    private static Team team(String code, String name, String... names) {
        double[] batting = {.85, .8, .9, .8, .75, .7, .5, .35, .25, .15, .1};
        var players = new java.util.ArrayList<Player>();
        for (int i = 0; i < names.length; i++) players.add(new Player(names[i], batting[i], i >= 5));
        return new Team(code, name, List.copyOf(players));
    }
}
