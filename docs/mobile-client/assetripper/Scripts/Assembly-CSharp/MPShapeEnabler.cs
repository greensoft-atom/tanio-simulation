using UnityEngine;

public class MPShapeEnabler : MonoBehaviour
{
	public MPShapeLogic shapeLogic;

	public MPShapeTakeDamage shapeTakeDamage;

	public Collider thisCollider;

	private void Awake()
	{
		shapeLogic.enabled = false;
		thisCollider.enabled = false;
	}

	private void OnBecameInvisible()
	{
		shapeLogic.enabled = false;
		thisCollider.enabled = false;
		if (shapeTakeDamage.healthCanvas.activeInHierarchy)
		{
			shapeTakeDamage.SetHealthCanvas(state: false);
		}
	}

	private void OnBecameVisible()
	{
		shapeLogic.enabled = true;
		thisCollider.enabled = true;
		if (!shapeTakeDamage.IsFull())
		{
			shapeTakeDamage.SetHealthCanvas(state: true);
		}
	}
}
