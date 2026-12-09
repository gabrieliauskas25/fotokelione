using UnityEngine;
using System.Collections.Generic;

// Mini žaidimas „Dronas virš miesto“: skrendi kamera ir renki monetas, kol nesibaigė laikas.
// Šį skriptą uždėkite ant kameros (ArcGIS Camera).
public class Zaidimas : MonoBehaviour
{
    public float laikas = 60f;     // žaidimo trukmė sekundėmis
    public float atstumas = 40f;   // kaip arti (metrais) reikia priskristi, kad moneta būtų paimta

    int taskai = 0;
    List<GameObject> monetos = new List<GameObject>();

    void Start()
    {
        // Surandame visus objektus, kurių pavadinimas prasideda „Moneta“
        foreach (GameObject o in FindObjectsOfType<GameObject>())
            if (o.name.StartsWith("Moneta")) monetos.Add(o);
    }

    void Update()
    {
        if (laikas <= 0 || taskai == monetos.Count) return;   // žaidimas baigtas
        laikas -= Time.deltaTime;                              // mažiname laiką

        foreach (GameObject m in monetos)
        {
            // Jei moneta dar matoma ir kamera pakankamai arti – paimame ją
            if (m.activeSelf && Vector3.Distance(transform.position, m.transform.position) < atstumas)
            {
                m.SetActive(false);   // moneta dingsta
                taskai++;             // +1 taškas
            }
        }
    }

    void OnGUI()
    {
        // Tekstas ekrane: taškai ir laikas
        GUI.skin.label.fontSize = 32;
        GUI.Label(new Rect(20, 20, 800, 50), "Taškai: " + taskai + " / " + monetos.Count);

        if (taskai == monetos.Count && monetos.Count > 0) GUI.Label(new Rect(20, 70, 800, 50), "Laimėjai! Surinkai visas monetas!");
        else if (laikas > 0) GUI.Label(new Rect(20, 70, 800, 50), "Laikas: " + Mathf.CeilToInt(laikas));
        else GUI.Label(new Rect(20, 70, 800, 50), "Laikas baigėsi! Žaidimas baigtas.");
    }
}
