package common;

import java.io.FileInputStream;
import java.util.Properties;

public class DBAClientTest {
    /*
        Test only: shows the details of the rescue challenge set in .env
        and the agentTypeId of each role. Starts no run.
    */

    public static void main(String[] args) throws Exception {
        Properties env = new Properties();
        try (FileInputStream in = new FileInputStream(".env")) {
            env.load(in);
        }
        DBAClient client = new DBAClient(env.getProperty("DBA_LAB_URL"), env.getProperty("DBA_TOKEN"));
        long challengeId = Long.parseLong(env.getProperty("DBA_CHALLENGE_ID").trim());

        System.out.println("Details : " + client.getChallenge(challengeId));
        for (String role : new String[]{"SANTA", "PRINCIPAL", "RUDOLPH"}) {
            System.out.println(role + " -> agentTypeId " + client.findAgentTypeId(challengeId, role));
        }
    }
}