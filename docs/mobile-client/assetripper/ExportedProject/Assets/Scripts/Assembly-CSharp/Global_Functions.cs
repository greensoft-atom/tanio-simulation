using System.Diagnostics;
using UnityEngine;

public class Global_Functions : MonoBehaviour
{
	private static Stopwatch watch;

	public static void ClearLog()
	{
	}

	public static void StartExecutionTime()
	{
		watch = Stopwatch.StartNew();
	}

	public static void EndExecutionTime()
	{
		watch.Stop();
		double num = watch.ElapsedMilliseconds;
		MonoBehaviour.print("Execution Time " + num / 1000.0 + " ms");
	}

	public static void DeletePlayerPrefs()
	{
		ClearLog();
		PlayerPrefs.DeleteAll();
		MonoBehaviour.print("Playerprefs Deleted");
	}
}
