using UnityEngine;

public class MPDiamondEnabler : MonoBehaviour
{
	public MPDiamondLogic mpDiamondLogic;

	public Collider thisCollider;

	private void Awake()
	{
		mpDiamondLogic.enabled = false;
		thisCollider.enabled = false;
	}

	private void OnBecameInvisible()
	{
		mpDiamondLogic.enabled = false;
		thisCollider.enabled = false;
	}

	private void OnBecameVisible()
	{
		mpDiamondLogic.enabled = true;
		thisCollider.enabled = true;
	}
}
