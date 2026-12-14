using UnityEngine;

public class ToggleVisible : MonoBehaviour
{
	private AllReferencesManager localReferencesManager;

	private void Awake()
	{
		localReferencesManager = base.transform.parent.parent.parent.GetComponent<AllReferencesManager>();
	}

	private void OnBecameInvisible()
	{
		localReferencesManager.visibilityManager.OnBecameInvisible();
	}

	private void OnBecameVisible()
	{
		localReferencesManager.visibilityManager.OnBecameVisible();
	}
}
