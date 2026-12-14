using UnityEngine;
using UnityEngine.SceneManagement;

public class LoadScene : MonoBehaviour
{
	[Header("Values")]
	public string levelName;

	private void Start()
	{
		SceneManager.LoadScene(levelName);
	}
}
